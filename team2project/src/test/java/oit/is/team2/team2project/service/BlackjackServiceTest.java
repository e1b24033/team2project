package oit.is.team2.team2project.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import oit.is.team2.team2project.model.BlackjackGame;
import oit.is.team2.team2project.model.BlackjackGame.Action;
import oit.is.team2.team2project.model.BlackjackGame.Card;
import oit.is.team2.team2project.model.Player;
import oit.is.team2.team2project.service.BlackjackService.CardSupplier;

class BlackjackServiceTest {

  @Test
  void 初期カード配布で各プレイヤーとディーラーの手札と得点を取得できる() {
    BlackjackService service = new BlackjackService();
    List<Player> players = List.of(new Player("alice"), new Player("bob"));
    List<Card> cards = List.of(
        new Card("A", "SPADE"),
        new Card("9", "HEART"),
        new Card("K", "DIAMOND"),
        new Card("7", "CLUB"),
        new Card("6", "SPADE"),
        new Card("10", "HEART"));
    CardSupplier fixedSupplier = fixedSupplier(cards);

    BlackjackGame game = service.dealInitialCards(players, fixedSupplier);

    assertEquals(BlackjackGame.GameStatus.IN_PROGRESS, game.getStatus());
    assertEquals(List.of(cards.get(0), cards.get(3)), game.getPlayerHand("alice"));
    assertEquals(18, game.getPlayerScore("alice"));
    assertEquals(List.of(cards.get(1), cards.get(4)), game.getPlayerHand("bob"));
    assertEquals(15, game.getPlayerScore("bob"));
    assertEquals(List.of(cards.get(2), cards.get(5)), game.getDealerHand());
    assertEquals(20, game.getDealerScore());
  }

  @Test
  void エースを含む手札は21を超える場合に11ではなく1として得点計算する() {
    assertEquals(21, BlackjackGame.calculateScore(List.of(
        new Card("A", "SPADE"), new Card("K", "HEART"))));
    assertEquals(12, BlackjackGame.calculateScore(List.of(
        new Card("A", "SPADE"), new Card("A", "HEART"), new Card("10", "CLUB"))));
  }

  @Test
  void 参加者が2人未満または4人超過の場合は初期カードを配布できない() {
    BlackjackService service = new BlackjackService();

    assertThrows(IllegalArgumentException.class,
        () -> service.dealInitialCards(List.of(new Player("alice")), fixedSupplier(List.of())));
    assertThrows(IllegalArgumentException.class,
        () -> service.dealInitialCards(List.of(
            new Player("p1"), new Player("p2"), new Player("p3"),
            new Player("p4"), new Player("p5")), fixedSupplier(List.of())));
  }

  @Test
  void ヒットで手札得点が更新されスタンドフォールドとタイムアウトを処理できる() {
    BlackjackService service = new BlackjackService();
    List<Player> players = List.of(new Player("alice"), new Player("bob"));
    List<Card> cards = List.of(
        new Card("9", "HEART"), new Card("7", "CLUB"),
        new Card("K", "DIAMOND"), new Card("10", "SPADE"),
        new Card("6", "HEART"), new Card("8", "CLUB"),
        new Card("2", "SPADE"));
    BlackjackGame game = service.dealInitialCards(players, fixedSupplier(cards));

    Card hitCard = service.hit(game, "alice", fixedSupplier(List.of(cards.get(6))));

    assertEquals(cards.get(6), hitCard);
    assertEquals(Action.HIT, game.getPlayerAction("alice"));
    assertEquals(21, game.getPlayerScore("alice"));

    service.stand(game, "bob");
    assertEquals(Action.STAND, game.getPlayerAction("bob"));
    assertThrows(IllegalStateException.class,
        () -> service.fold(game, "bob"));

    service.fold(game, "alice");
    assertEquals(Action.FOLD, game.getPlayerAction("alice"));

    BlackjackGame timeoutGame = service.dealInitialCards(players, fixedSupplier(cards));
    Instant now = Instant.parse("2026-12-07T10:00:00Z");
    timeoutGame.setLastActionAt("alice", now.minusSeconds(59));
    assertEquals(false, service.applyTimeout(timeoutGame, "alice", now));
    timeoutGame.setLastActionAt("alice", now.minusSeconds(60));
    assertEquals(true, service.applyTimeout(timeoutGame, "alice", now));
    assertEquals(Action.STAND, timeoutGame.getPlayerAction("alice"));
  }

  private static CardSupplier fixedSupplier(List<Card> cards) {
    int[] index = { 0 };
    return () -> cards.get(index[0]++);
  }
}
