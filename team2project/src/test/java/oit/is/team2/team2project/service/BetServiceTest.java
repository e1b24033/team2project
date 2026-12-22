package oit.is.team2.team2project.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import oit.is.team2.team2project.model.Bet;
import oit.is.team2.team2project.model.Chip;
import oit.is.team2.team2project.model.ChipMapper;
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

  private ChipMapper chipMapperWith(Map<String, Integer> balances) {
    Map<String, Integer> mutableBalances = new HashMap<>(balances);
    return new ChipMapper() {
      @Override
      public int insertChip(Chip chip) {
        mutableBalances.put(chip.getPlayerName(), chip.getBalance());
        return 1;
      }

      @Override
      public Chip selectByPlayerName(String playerName) {
        Integer balance = mutableBalances.get(playerName);
        return balance == null ? null : new Chip(playerName, balance);
      }

      @Override
      public int updateBalance(String playerName, int balance) {
        if (!mutableBalances.containsKey(playerName)) {
          return 0;
        }
        mutableBalances.put(playerName, balance);
        return 1;
      }
    };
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

  @Test
  void 全員の残高が十分なら共通賭け金を同額差し引く() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 100, "player2", 50));
    Random random = new Random() {
      @Override
      public int nextInt(int bound) {
        return 1;
      }
    };
    BetService service = new BetService(room, chipMapper, random);

    service.determineCommonBet();
    BetService.BetResult result = service.payCommonBet();

    assertTrue(result.success());
    assertEquals(50, chipMapper.selectByPlayerName("player1").getBalance());
    assertEquals(0, chipMapper.selectByPlayerName("player2").getBalance());
    assertTrue(service.getBets().stream().allMatch(Bet::isPaid));
  }

  @Test
  void 一人でも残高不足なら支払いせず理由を返す() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 100, "player2", 40));
    Random random = new Random() {
      @Override
      public int nextInt(int bound) {
        return 1;
      }
    };
    BetService service = new BetService(room, chipMapper, random);

    service.determineCommonBet();
    BetService.BetResult result = service.payCommonBet();

    assertFalse(result.success());
    assertTrue(result.message().contains("不足"));
    assertEquals(100, chipMapper.selectByPlayerName("player1").getBalance());
    assertEquals(40, chipMapper.selectByPlayerName("player2").getBalance());
    assertTrue(service.getBets().stream().noneMatch(Bet::isPaid));
  }

  @Test
  void 未登録プレイヤーがいる場合も支払いせず理由を返す() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 100));
    Random random = new Random() {
      @Override
      public int nextInt(int bound) {
        return 0;
      }
    };
    BetService service = new BetService(room, chipMapper, random);

    service.determineCommonBet();
    BetService.BetResult result = service.payCommonBet();

    assertFalse(result.success());
    assertTrue(result.message().contains("登録"));
    assertEquals(100, chipMapper.selectByPlayerName("player1").getBalance());
  }

  @Test
  void 共通賭け金が未決定なら支払いを拒否する() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 100, "player2", 100));
    BetService service = new BetService(room, chipMapper, new Random());

    BetService.BetResult result = service.payCommonBet();

    assertFalse(result.success());
    assertTrue(result.message().contains("決定"));
  }

  @Test
  void 支払い済みの賭け金をフォールドすると半額を切り上げて一度返却する() {
    GameRoom room = roomWith(2);
    Bet bet = new Bet("player1", 51);
    bet.setPaid(true);
    room.setBets(new ArrayList<>(List.of(bet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 49));
    BetService service = new BetService(room, chipMapper, new Random());

    BetService.BetResult result = service.refundHalfBet("player1");

    assertTrue(result.success());
    assertEquals(26, result.amount());
    assertEquals(75, chipMapper.selectByPlayerName("player1").getBalance());
    assertTrue(bet.isReturned());
    assertTrue(bet.isSettled());
  }

  @Test
  void 返却済みの賭け金を再度返却しようとしても残高は増えない() {
    GameRoom room = roomWith(2);
    Bet bet = new Bet("player1", 100);
    bet.setPaid(true);
    room.setBets(new ArrayList<>(List.of(bet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 0));
    BetService service = new BetService(room, chipMapper, new Random());

    BetService.BetResult firstResult = service.refundHalfBet("player1");
    BetService.BetResult secondResult = service.refundHalfBet("player1");

    assertTrue(firstResult.success());
    assertFalse(secondResult.success());
    assertEquals(50, chipMapper.selectByPlayerName("player1").getBalance());
  }

  @Test
  void 未払いの賭け金は返却されない() {
    GameRoom room = roomWith(2);
    Bet bet = new Bet("player1", 100);
    room.setBets(new ArrayList<>(List.of(bet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 0));
    BetService service = new BetService(room, chipMapper, new Random());

    BetService.BetResult result = service.refundHalfBet("player1");

    assertFalse(result.success());
    assertEquals(0, chipMapper.selectByPlayerName("player1").getBalance());
    assertFalse(bet.isReturned());
  }

  @Test
  void プレイヤーが自ターンで範囲内の掛け金を支払える() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 100, "player2", 100));
    BetService service = new BetService(room, chipMapper, new Random());

    assertTrue(service.initializePlayerBets().success());
    BetService.BetResult firstResult = service.payPlayerBet("player1", 30);

    assertTrue(firstResult.success());
    assertEquals(30, firstResult.amount());
    assertEquals(70, chipMapper.selectByPlayerName("player1").getBalance());
    assertEquals("player2", service.getCurrentBetPlayerName());
    assertFalse(service.areAllBetsPaid());

    assertTrue(service.payPlayerBet("player2", 20).success());
    assertEquals(80, chipMapper.selectByPlayerName("player2").getBalance());
    assertTrue(service.areAllBetsPaid());
  }

  @Test
  void 掛け金が範囲外なら支払わず自ターンを進めない() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 100, "player2", 100));
    BetService service = new BetService(room, chipMapper, new Random());
    service.initializePlayerBets();

    assertFalse(service.payPlayerBet("player1", 0).success());
    assertFalse(service.payPlayerBet("player1", 101).success());
    assertEquals(100, chipMapper.selectByPlayerName("player1").getBalance());
    assertEquals("player1", service.getCurrentBetPlayerName());
  }

  @Test
  void 自ターン以外や支払い済みプレイヤーは再支払できない() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 100, "player2", 100));
    BetService service = new BetService(room, chipMapper, new Random());
    service.initializePlayerBets();

    assertFalse(service.payPlayerBet("player2", 10).success());
    assertTrue(service.payPlayerBet("player1", 10).success());
    assertFalse(service.payPlayerBet("player1", 10).success());
  }
  // Issue #64 AC1/AC2: ラウンド開始時に全プレイヤーへ50チップを加算する
  @Test
  void ラウンド開始時に全プレイヤーへ50チップを付与する() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 500, "player2", 500));
    BetService service = new BetService(room, chipMapper, new Random());

    BetService.BetResult result = service.grantRoundBonus();

    assertTrue(result.success());
    assertEquals(BetService.ROUND_BONUS, result.amount());
    assertEquals(550, chipMapper.selectByPlayerName("player1").getBalance());
    assertEquals(550, chipMapper.selectByPlayerName("player2").getBalance());
  }

  // Issue #64 AC3: 前ラウンドで変動した残高へ50チップを加算し、ラウンドごとに付与する
  @Test
  void 変動後の残高へラウンドごとに50チップを加算する() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 430, "player2", 620));
    BetService service = new BetService(room, chipMapper, new Random());

    assertTrue(service.grantRoundBonus().success());
    assertEquals(480, chipMapper.selectByPlayerName("player1").getBalance());
    assertEquals(670, chipMapper.selectByPlayerName("player2").getBalance());

    chipMapper.updateBalance("player1", 300);
    assertTrue(service.grantRoundBonus().success());
    assertEquals(350, chipMapper.selectByPlayerName("player1").getBalance());
    assertEquals(720, chipMapper.selectByPlayerName("player2").getBalance());
  }

  // Issue #64 計画3: 付与できないプレイヤーがいれば誰にも付与しない
  @Test
  void 未登録プレイヤーがいればラウンド付与を部分的に行わない() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 500));
    BetService service = new BetService(room, chipMapper, new Random());

    BetService.BetResult result = service.grantRoundBonus();

    assertFalse(result.success());
    assertEquals(500, chipMapper.selectByPlayerName("player1").getBalance());
  }

  // Issue #64 AC4: 付与後の残高が掛け金上限になる
  @Test
  void 付与後の残高を上限として掛け金を支払える() {
    GameRoom room = roomWith(2);
    ChipMapper chipMapper = chipMapperWith(Map.of("player1", 500, "player2", 500));
    BetService service = new BetService(room, chipMapper, new Random());
    service.grantRoundBonus();
    service.initializePlayerBets();

    assertFalse(service.payPlayerBet("player1", 551).success());
    assertTrue(service.payPlayerBet("player1", 550).success());
    assertEquals(0, chipMapper.selectByPlayerName("player1").getBalance());
    assertTrue(service.payPlayerBet("player2", 1).success());
    assertEquals(549, chipMapper.selectByPlayerName("player2").getBalance());
  }
}
