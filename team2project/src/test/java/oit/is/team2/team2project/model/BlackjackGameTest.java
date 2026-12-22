package oit.is.team2.team2project.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import oit.is.team2.team2project.model.BlackjackGame.Action;
import oit.is.team2.team2project.model.BlackjackGame.Card;
import oit.is.team2.team2project.model.BlackjackGame.GameStatus;

class BlackjackGameTest {

  private BlackjackGame gameWith(int count) {
    BlackjackGame game = new BlackjackGame();
    for (int i = 1; i <= count; i++) {
      game.addPlayer("player" + i);
    }
    return game;
  }

  @Test
  void 参加者2人から4人のゲーム状態を生成すると各プレイヤーの状態を保持する() {
    BlackjackGame game = new BlackjackGame(List.of(
        new Player("alice"),
        new Player("bob"),
        new Player("carol")));

    assertEquals(3, game.getPlayerCount());
    assertEquals(Action.WAITING, game.getPlayerAction("alice"));
    assertEquals(Action.WAITING, game.getPlayerAction("bob"));
    assertEquals(Action.WAITING, game.getPlayerAction("carol"));
  }

  @Test
  void 参加者が2人未満または4人超過の場合はゲーム状態を生成できない() {
    assertThrows(IllegalArgumentException.class,
        () -> new BlackjackGame(List.of(new Player("alice"))));

    assertThrows(IllegalArgumentException.class,
        () -> new BlackjackGame(List.of(
            new Player("p1"),
            new Player("p2"),
            new Player("p3"),
            new Player("p4"),
            new Player("p5"))));
  }

  @Test
  void 各プレイヤーの手札得点と行動状態を保持できる() {
    BlackjackGame game = gameWith(2);
    Card ace = new Card("A", "SPADE");

    game.addCardToPlayer("player1", ace);
    game.setPlayerScore("player1", 11);

    assertEquals(List.of(ace), game.getPlayerHand("player1"));
    assertEquals(11, game.getPlayerScore("player1"));
  }

  @Test
  void ヒットスタンドフォールドの行動を区別して更新できる() {
    BlackjackGame game = gameWith(2);

    game.updateAction("player1", Action.HIT);
    game.updateAction("player2", Action.STAND);

    assertEquals(Action.HIT, game.getPlayerAction("player1"));
    assertEquals(Action.STAND, game.getPlayerAction("player2"));

    game.updateAction("player1", Action.FOLD);

    assertEquals(Action.FOLD, game.getPlayerAction("player1"));
  }

  @Test
  void ディーラーの手札得点とゲーム状態を保持できる() {
    BlackjackGame game = gameWith(2);
    Card king = new Card("K", "HEART");

    game.addCardToDealer(king);
    game.setDealerScore(10);
    game.setStatus(GameStatus.IN_PROGRESS);

    assertEquals(List.of(king), game.getDealerHand());
    assertEquals(10, game.getDealerScore());
    assertEquals(GameStatus.IN_PROGRESS, game.getStatus());
  }

  @Test
  void スタンドまたはフォールド後は追加操作を受け付けない() {
    BlackjackGame game = gameWith(2);
    game.setStatus(GameStatus.IN_PROGRESS);
    Instant now = Instant.parse("2026-12-07T10:00:00Z");

    game.recordAction("player1", Action.STAND, now);

    assertThrows(IllegalStateException.class,
        () -> game.recordAction("player1", Action.HIT, now.plusSeconds(1)));

    game.recordAction("player2", Action.FOLD, now);
    assertThrows(IllegalStateException.class,
        () -> game.recordAction("player2", Action.STAND, now.plusSeconds(1)));
  }

  @Test
  void 最後の操作から1分経過すると自動スタンドになる() {
    BlackjackGame game = gameWith(2);
    game.setStatus(GameStatus.IN_PROGRESS);
    Instant firstAction = Instant.parse("2026-12-07T10:00:00Z");
    game.setLastActionAt("player1", firstAction);

    assertEquals(false,
        game.applyTimeout("player1", firstAction.plus(Duration.ofSeconds(59)), Duration.ofMinutes(1)));
    assertEquals(Action.WAITING, game.getPlayerAction("player1"));

    assertEquals(true,
        game.applyTimeout("player1", firstAction.plus(Duration.ofMinutes(1)), Duration.ofMinutes(1)));
    assertEquals(Action.STAND, game.getPlayerAction("player1"));
  }

  @Test
  void 最初の2枚が21点ならブラックジャックと判定する() {
    List<Card> hand = List.of(
        new Card("A", "SPADE"),
        new Card("K", "HEART"));

    assertEquals(true, BlackjackGame.isBlackjack(hand));
  }

  @Test
  void 三枚で21点になった場合はブラックジャックではない() {
    List<Card> hand = List.of(
        new Card("7", "SPADE"),
        new Card("7", "HEART"),
        new Card("7", "CLUB"));

    assertEquals(false, BlackjackGame.isBlackjack(hand));
  }

  @Test
  void 最初のプレイヤーだけが手番でヒットすると手番を維持する() {
    BlackjackGame game = gameWith(2);
    game.setStatus(GameStatus.IN_PROGRESS);
    Instant now = Instant.parse("2026-12-07T10:00:00Z");

    assertTrue(game.isActionAllowed("player1"));
    assertFalse(game.isActionAllowed("player2"));

    game.recordAction("player1", Action.HIT, now);

    assertTrue(game.isActionAllowed("player1"));
    assertFalse(game.isActionAllowed("player2"));
  }

  @Test
  void スタンドまたはフォールドすると次のプレイヤーへ進む() {
    BlackjackGame game = gameWith(2);
    game.setStatus(GameStatus.IN_PROGRESS);
    Instant now = Instant.parse("2026-12-07T10:00:00Z");

    game.recordAction("player1", Action.STAND, now);

    assertFalse(game.isActionAllowed("player1"));
    assertTrue(game.isActionAllowed("player2"));

    game.recordAction("player2", Action.FOLD, now.plusSeconds(1));

    assertFalse(game.isActionAllowed("player1"));
    assertFalse(game.isActionAllowed("player2"));
  }

  @Test
  void バースト後は次のプレイヤーへ進む() {
    BlackjackGame game = gameWith(2);
    game.setStatus(GameStatus.IN_PROGRESS);
    game.setPlayerScore("player1", 22);
    Instant now = Instant.parse("2026-12-07T10:00:00Z");

    game.recordAction("player1", Action.HIT, now);

    assertFalse(game.isActionAllowed("player1"));
    assertTrue(game.isActionAllowed("player2"));
  }

  @Test
  void ラウンド番号は初期値1で最大ラウンド7まで進められる() {
    BlackjackGame game = gameWith(2);

    assertEquals(1, game.getRoundNumber());
    assertEquals(false, game.isFinalRound());

    for (int round = 2; round <= BlackjackGame.MAX_ROUNDS; round++) {
      game.nextRound();
      assertEquals(round, game.getRoundNumber());
    }

    assertEquals(true, game.isFinalRound());
    assertThrows(IllegalStateException.class, game::nextRound);
  }
}
