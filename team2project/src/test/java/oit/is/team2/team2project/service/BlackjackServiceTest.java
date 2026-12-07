package oit.is.team2.team2project.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import oit.is.team2.team2project.model.BlackjackGame;
import oit.is.team2.team2project.model.BlackjackGame.Action;
import oit.is.team2.team2project.model.BlackjackGame.Card;
import oit.is.team2.team2project.model.BlackjackGame.Outcome;
import oit.is.team2.team2project.model.Bet;
import oit.is.team2.team2project.model.Chip;
import oit.is.team2.team2project.model.ChipMapper;
import oit.is.team2.team2project.model.GameRoom;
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

  private BlackjackGame gameWithHands(List<Card> playerHand, List<Card> dealerHand) {
    BlackjackGame game = new BlackjackGame(List.of(
        new Player("alice"), new Player("bob")));

    for (Card card : playerHand) {
      game.addCardToPlayer("alice", card);
    }
    game.setPlayerScore("alice", BlackjackGame.calculateScore(playerHand));

    for (Card card : dealerHand) {
      game.addCardToDealer(card);
    }
    game.setDealerScore(BlackjackGame.calculateScore(dealerHand));

    return game;
  }

  private ChipMapper chipMapperWith(Map<String, Integer> initialBalances) {
    Map<String, Integer> balances = new HashMap<>(initialBalances);
    return new ChipMapper() {
      @Override
      public int insertChip(Chip chip) {
        balances.put(chip.getPlayerName(), chip.getBalance());
        return 1;
      }

      @Override
      public Chip selectByPlayerName(String playerName) {
        Integer balance = balances.get(playerName);
        return balance == null ? null : new Chip(playerName, balance);
      }

      @Override
      public int updateBalance(String playerName, int balance) {
        if (!balances.containsKey(playerName)) {
          return 0;
        }
        balances.put(playerName, balance);
        return 1;
      }
    };
  }

  private BlackjackGame settleableGame(List<Card> playerHand, List<Card> dealerHand) {
    BlackjackGame game = gameWithHands(playerHand, dealerHand);
    game.setStatus(BlackjackGame.GameStatus.IN_PROGRESS);
    game.updateAction("alice", Action.STAND);
    game.updateAction("bob", Action.STAND);
    return game;
  }

  private BlackjackService settlementService(GameRoom room, ChipMapper chipMapper) {
    BetService betService = new BetService(room, chipMapper, new Random());
    return new BlackjackService(chipMapper, betService, Clock.systemUTC());
  }

  private static CardSupplier fixedSupplier(List<Card> cards) {
    int[] index = { 0 };
    return () -> cards.get(index[0]++);
  }

  @Test
  void ディーラーは17点になるまでカードを引き17点で止まる() {
    BlackjackService service = new BlackjackService();
    List<Player> players = List.of(new Player("alice"), new Player("bob"));
    List<Card> initialCards = List.of(
        new Card("2", "SPADE"),
        new Card("3", "HEART"),
        new Card("4", "CLUB"),
        new Card("5", "SPADE"),
        new Card("6", "HEART"),
        new Card("6", "DIAMOND"));
    BlackjackGame game = service.dealInitialCards(players, fixedSupplier(initialCards));

    service.playDealerTurn(game, fixedSupplier(List.of(new Card("7", "CLUB"))));

    assertEquals(17, game.getDealerScore());
    assertEquals(3, game.getDealerHand().size());
  }

  @Test
  void 最初の2枚で21点になりディーラーがブラックジャックでなければブラックジャック勝ち() {
    BlackjackGame game = new BlackjackGame(List.of(
        new Player("alice"), new Player("bob")));
    game.addCardToPlayer("alice", new Card("A", "SPADE"));
    game.addCardToPlayer("alice", new Card("K", "HEART"));
    game.setPlayerScore("alice", 21);
    game.addCardToDealer(new Card("10", "CLUB"));
    game.addCardToDealer(new Card("7", "DIAMOND"));
    game.setDealerScore(17);

    BlackjackService service = new BlackjackService();

    assertEquals(Outcome.BLACKJACK_WIN,
        service.determineOutcome(game, "alice"));
  }

  @Test
  void プレイヤーの得点がディーラーより高ければ通常勝ちになる() {
    BlackjackGame game = gameWithHands(
        List.of(new Card("10", "SPADE"), new Card("9", "HEART")),
        List.of(new Card("10", "CLUB"), new Card("8", "DIAMOND")));

    BlackjackService service = new BlackjackService();

    assertEquals(Outcome.WIN,
        service.determineOutcome(game, "alice"));
  }

  @Test
  void ディーラーがブラックジャックでプレイヤーが後から21点になった場合は引き分けになる() {
    BlackjackGame game = gameWithHands(
        List.of(
            new Card("7", "SPADE"),
            new Card("7", "HEART"),
            new Card("7", "CLUB")),
        List.of(
            new Card("A", "DIAMOND"),
            new Card("K", "CLUB")));

    BlackjackService service = new BlackjackService();

    assertEquals(Outcome.PUSH,
        service.determineOutcome(game, "alice"));
  }

  @Test
  void ブラックジャック勝利では賭け金と勝ち分1点5倍を残高へ返す() {
    BlackjackGame game = settleableGame(
        List.of(new Card("A", "SPADE"), new Card("K", "HEART")),
        List.of(new Card("10", "CLUB"), new Card("7", "DIAMOND")));
    GameRoom room = new GameRoom();
    Bet aliceBet = new Bet("alice", 50);
    aliceBet.setPaid(true);
    Bet bobBet = new Bet("bob", 50);
    bobBet.setPaid(true);
    room.setBets(new java.util.ArrayList<>(List.of(aliceBet, bobBet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("alice", 0, "bob", 0));
    BlackjackService service = settlementService(room, chipMapper);

    BlackjackService.SettlementResult result = service.settle(game, fixedSupplier(List.of()));

    assertTrue(result.success());
    assertEquals(125, chipMapper.selectByPlayerName("alice").getBalance());
    assertEquals(Outcome.BLACKJACK_WIN, game.getPlayerState("alice").getOutcome());
    assertEquals(125, game.getPlayerState("alice").getPayout());
    assertTrue(game.getPlayerState("alice").isSettled());
    assertEquals(BlackjackGame.GameStatus.FINISHED, game.getStatus());
  }

  @Test
  void 通常勝利では賭け金込み2倍を返し二重精算しない() {
    BlackjackGame game = settleableGame(
        List.of(new Card("10", "SPADE"), new Card("9", "HEART")),
        List.of(new Card("10", "CLUB"), new Card("7", "DIAMOND")));
    GameRoom room = new GameRoom();
    Bet aliceBet = new Bet("alice", 50);
    aliceBet.setPaid(true);
    Bet bobBet = new Bet("bob", 50);
    bobBet.setPaid(true);
    room.setBets(new java.util.ArrayList<>(List.of(aliceBet, bobBet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("alice", 0, "bob", 0));
    BlackjackService service = settlementService(room, chipMapper);

    BlackjackService.SettlementResult result = service.settle(game, fixedSupplier(List.of()));
    BlackjackService.SettlementResult repeatedResult = service.settle(game, fixedSupplier(List.of()));

    assertTrue(result.success());
    assertFalse(repeatedResult.success());
    assertEquals(100, chipMapper.selectByPlayerName("alice").getBalance());
    assertEquals(Outcome.WIN, game.getPlayerState("alice").getOutcome());
  }

  @Test
  void 引き分けでは賭け金だけ返す() {
    BlackjackGame game = settleableGame(
        List.of(new Card("10", "SPADE"), new Card("8", "HEART")),
        List.of(new Card("10", "CLUB"), new Card("8", "DIAMOND")));
    GameRoom room = new GameRoom();
    Bet aliceBet = new Bet("alice", 50);
    aliceBet.setPaid(true);
    Bet bobBet = new Bet("bob", 50);
    bobBet.setPaid(true);
    room.setBets(new java.util.ArrayList<>(List.of(aliceBet, bobBet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("alice", 0, "bob", 0));
    BlackjackService service = settlementService(room, chipMapper);

    BlackjackService.SettlementResult result = service.settle(game, fixedSupplier(List.of()));

    assertTrue(result.success());
    assertEquals(50, chipMapper.selectByPlayerName("alice").getBalance());
    assertEquals(Outcome.PUSH, game.getPlayerState("alice").getOutcome());
  }

  @Test
  void バーストでは返却せず結果を保存する() {
    BlackjackGame game = settleableGame(
        List.of(new Card("10", "SPADE"), new Card("8", "HEART"), new Card("5", "CLUB")),
        List.of(new Card("10", "CLUB"), new Card("7", "DIAMOND")));
    game.updateAction("alice", Action.HIT);
    GameRoom room = new GameRoom();
    Bet aliceBet = new Bet("alice", 50);
    aliceBet.setPaid(true);
    Bet bobBet = new Bet("bob", 50);
    bobBet.setPaid(true);
    room.setBets(new java.util.ArrayList<>(List.of(aliceBet, bobBet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("alice", 0, "bob", 0));
    BlackjackService service = settlementService(room, chipMapper);

    BlackjackService.SettlementResult result = service.settle(game, fixedSupplier(List.of()));

    assertTrue(result.success());
    assertEquals(0, chipMapper.selectByPlayerName("alice").getBalance());
    assertEquals(Outcome.LOSS, game.getPlayerState("alice").getOutcome());
    assertEquals(0, game.getPlayerState("alice").getPayout());
  }

  @Test
  void フォールドでは賭け金の半分を返す() {
    BlackjackGame game = settleableGame(
        List.of(new Card("10", "SPADE"), new Card("9", "HEART")),
        List.of(new Card("10", "CLUB"), new Card("7", "DIAMOND")));
    game.updateAction("alice", Action.FOLD);
    GameRoom room = new GameRoom();
    Bet aliceBet = new Bet("alice", 50);
    aliceBet.setPaid(true);
    Bet bobBet = new Bet("bob", 50);
    bobBet.setPaid(true);
    room.setBets(new java.util.ArrayList<>(List.of(aliceBet, bobBet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("alice", 0, "bob", 0));
    BlackjackService service = settlementService(room, chipMapper);

    BlackjackService.SettlementResult result = service.settle(game, fixedSupplier(List.of()));

    assertTrue(result.success());
    assertEquals(25, chipMapper.selectByPlayerName("alice").getBalance());
    assertTrue(aliceBet.isReturned());
    assertTrue(aliceBet.isSettled());
  }

  @Test
  void 全員の行動が終わる前は精算を開始しない() {
    BlackjackGame game = gameWithHands(
        List.of(new Card("10", "SPADE"), new Card("9", "HEART")),
        List.of(new Card("10", "CLUB"), new Card("7", "DIAMOND")));
    game.setStatus(BlackjackGame.GameStatus.IN_PROGRESS);
    GameRoom room = new GameRoom();
    Bet aliceBet = new Bet("alice", 50);
    aliceBet.setPaid(true);
    Bet bobBet = new Bet("bob", 50);
    bobBet.setPaid(true);
    room.setBets(new java.util.ArrayList<>(List.of(aliceBet, bobBet)));
    ChipMapper chipMapper = chipMapperWith(Map.of("alice", 0, "bob", 0));
    BlackjackService service = settlementService(room, chipMapper);

    BlackjackService.SettlementResult result = service.settle(game, fixedSupplier(List.of()));

    assertFalse(result.success());
    assertEquals(0, chipMapper.selectByPlayerName("alice").getBalance());
    assertEquals(BlackjackGame.GameStatus.IN_PROGRESS, game.getStatus());
  }
}
