package oit.is.team2.team2project.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BetTest {

  @Test
  void プレイヤーと賭け金を与えて生成すると賭け金と未払い状態を保持する() {
    Bet bet = new Bet("alice", 100);

    assertEquals("alice", bet.getPlayerName());
    assertEquals(100, bet.getAmount());
    assertFalse(bet.isPaid());
    assertFalse(bet.isReturned());
    assertFalse(bet.isSettled());
  }

  @Test
  void 支払い状態を更新すると支払い済み状態を取得できる() {
    Bet bet = new Bet("alice", 100);

    bet.setPaid(true);

    assertTrue(bet.isPaid());
  }

  @Test
  void 支払い済みの賭け情報で返却状態を更新すると精算済み状態を取得できる() {
    Bet bet = new Bet("alice", 100);
    bet.setPaid(true);

    bet.setReturned(true);

    assertTrue(bet.isReturned());
    assertTrue(bet.isSettled());
  }

  @Test
  void 支払い済みでも未返却なら精算済みではない() {
    Bet bet = new Bet("alice", 100);
    bet.setPaid(true);

    assertFalse(bet.isSettled());
  }
}
