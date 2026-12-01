package oit.is.team2.team2project.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import oit.is.team2.team2project.model.Bet;
import oit.is.team2.team2project.model.GameRoom;
import oit.is.team2.team2project.model.Player;

class BetServiceTest {

  private BetService fixedBetService(GameRoom room, int index) {
    Random random = new Random() {
      @Override
      public int nextInt(int bound) {
        return index;
      }
    };
    return new BetService(room, random);
  }

  private GameRoom roomWith(int count) {
    GameRoom room = new GameRoom();
    for (int i = 1; i <= count; i++) {
      room.addPlayer(new Player("player" + i));
    }
    return room;
  }

  @ParameterizedTest(name = "候補index={0}から決定した賭け金を適用できる")
  @ValueSource(ints = { 0, 1, 2 })
  void 候補のいずれかを共通賭け金として決定できる(int index) {
    GameRoom room = roomWith(2);
    BetService service = fixedBetService(room, index);

    BetService.BetResult result = service.determineCommonBet();

    assertTrue(result.success());
    assertTrue(BetService.BET_AMOUNTS.contains(result.amount()));
  }

  @Test
  void 参加者全員に決定した賭け金を同じ値で設定できる() {
    GameRoom room = roomWith(4);
    BetService service = fixedBetService(room, 1);

    BetService.BetResult result = service.determineCommonBet();
    List<Bet> bets = service.getBets();

    assertEquals(50, result.amount());
    assertEquals(List.of("player1", "player2", "player3", "player4"),
        bets.stream().map(Bet::getPlayerName).toList());
    assertTrue(bets.stream().allMatch(bet -> bet.getAmount() == 50));
  }

  @ParameterizedTest(name = "参加者が{0}人なら賭け金を決定できない")
  @ValueSource(ints = { 0, 1, 5 })
  void 開始可能人数以外では賭け金を決定できない(int count) {
    GameRoom room = roomWith(count);
    BetService service = fixedBetService(room, 0);

    BetService.BetResult result = service.determineCommonBet();

    assertFalse(result.success());
    assertEquals(0, result.amount());
    assertEquals(List.of(), service.getBets());
  }
}
