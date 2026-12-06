package oit.is.team2.team2project.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
}
