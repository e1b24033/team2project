package oit.is.team2.team2project.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oit.is.team2.team2project.model.BlackjackGame;
import oit.is.team2.team2project.model.BlackjackGame.Card;
import oit.is.team2.team2project.model.BlackjackGame.Outcome;
import oit.is.team2.team2project.model.Bet;
import oit.is.team2.team2project.model.Chip;
import oit.is.team2.team2project.model.ChipMapper;
import oit.is.team2.team2project.model.Player;

@Service
public class BlackjackService {
  public static final Duration ACTION_TIMEOUT = Duration.ofMinutes(1);

  private final Clock clock;
  private final ChipMapper chipMapper;
  private final BetService betService;

  public BlackjackService() {
    this(null, null, Clock.systemUTC());
  }

  @Autowired
  public BlackjackService(ChipMapper chipMapper, BetService betService) {
    this(chipMapper, betService, Clock.systemUTC());
  }

  BlackjackService(Clock clock) {
    this(null, null, clock);
  }

  BlackjackService(ChipMapper chipMapper, BetService betService, Clock clock) {
    this.chipMapper = chipMapper;
    this.betService = betService;
    this.clock = clock;
  }

  @FunctionalInterface
  public interface CardSupplier {
    Card draw();
  }

  public synchronized BlackjackGame dealInitialCards(Collection<Player> players, CardSupplier cardSupplier) {
    return dealInitialCards(players, cardSupplier, 1);
  }

  public synchronized BlackjackGame dealInitialCards(Collection<Player> players, CardSupplier cardSupplier,
      int roundNumber) {
    BlackjackGame.validatePlayerCount(players.size());

    BlackjackGame game = new BlackjackGame(players, roundNumber);
    game.setStatus(BlackjackGame.GameStatus.IN_PROGRESS);

    for (int cardRound = 0; cardRound < 2; cardRound++) {
      for (Player player : players) {
        game.addCardToPlayer(player.getName(), cardSupplier.draw());
      }
      game.addCardToDealer(cardSupplier.draw());
    }

    for (Player player : players) {
      List<Card> hand = game.getPlayerHand(player.getName());
      game.setPlayerScore(player.getName(), BlackjackGame.calculateScore(hand));
      game.setLastActionAt(player.getName(), clock.instant());
    }
    game.setDealerScore(BlackjackGame.calculateScore(game.getDealerHand()));

    return game;
  }

  public synchronized Card hit(BlackjackGame game, String playerName, CardSupplier cardSupplier) {
    if (!game.isActionAllowed(playerName)) {
      throw new IllegalStateException("追加操作を受け付けません: " + playerName);
    }
    Card card = cardSupplier.draw();
    game.addCardToPlayer(playerName, card);
    game.setPlayerScore(playerName, BlackjackGame.calculateScore(game.getPlayerHand(playerName)));
    game.recordAction(playerName, BlackjackGame.Action.HIT, clock.instant());
    return card;
  }

  public void stand(BlackjackGame game, String playerName) {
    game.recordAction(playerName, BlackjackGame.Action.STAND, clock.instant());
  }

  public void fold(BlackjackGame game, String playerName) {
    game.recordAction(playerName, BlackjackGame.Action.FOLD, clock.instant());
  }

  public synchronized void playDealerTurn(BlackjackGame game, CardSupplier cardSupplier) {
    while (game.getDealerScore() < 17) {
      game.addCardToDealer(cardSupplier.draw());
      game.setDealerScore(BlackjackGame.calculateScore(game.getDealerHand()));
    }
  }

  public Outcome determineOutcome(BlackjackGame game, String playerName) {
    BlackjackGame.PlayerState player = game.getPlayerState(playerName);
    if (player == null) {
      throw new IllegalArgumentException("参加プレイヤーではありません: " + playerName);
    }

    int playerScore = game.getPlayerScore(playerName);
    if (player.getAction() == BlackjackGame.Action.FOLD || playerScore > 21) {
      return Outcome.LOSS;
    }

    boolean playerBlackjack = BlackjackGame.isBlackjack(game.getPlayerHand(playerName));
    boolean dealerBlackjack = BlackjackGame.isBlackjack(game.getDealerHand());

    if (dealerBlackjack) {
      if (playerBlackjack || playerScore == 21) {
        return Outcome.PUSH;
      }
      return Outcome.LOSS;
    }

    if (playerBlackjack) {
      return Outcome.BLACKJACK_WIN;
    }

    int dealerScore = game.getDealerScore();
    if (dealerScore > 21 || playerScore > dealerScore) {
      return Outcome.WIN;
    }
    if (playerScore < dealerScore) {
      return Outcome.LOSS;
    }
    return Outcome.PUSH;
  }

  @Transactional
  public synchronized SettlementResult settle(BlackjackGame game, CardSupplier cardSupplier) {
    if (game.getStatus() != BlackjackGame.GameStatus.IN_PROGRESS) {
      return SettlementResult.failure("進行中のゲームではありません。");
    }
    if (!game.areAllPlayerActionsComplete()) {
      return SettlementResult.failure("全プレイヤーの行動が終了していません。");
    }
    if (chipMapper == null || betService == null) {
      return SettlementResult.failure("チップ精算を実行できません。");
    }

    Map<String, Bet> betsByPlayer = new HashMap<>();
    for (Bet bet : betService.getBets()) {
      betsByPlayer.put(bet.getPlayerName(), bet);
    }

    Map<String, Chip> chipsByPlayer = new HashMap<>();
    for (BlackjackGame.PlayerState player : game.getPlayerStates()) {
      String playerName = player.getPlayerName();
      Bet bet = betsByPlayer.get(playerName);
      if (bet == null || !bet.isPaid() || bet.isSettled() || bet.getAmount() <= 0) {
        return SettlementResult.failure(playerName + "の支払済み賭け情報がありません。");
      }

      Chip chip = chipMapper.selectByPlayerName(playerName);
      if (chip == null) {
        return SettlementResult.failure(playerName + "のチップ残高が登録されていません。");
      }
      chipsByPlayer.put(playerName, chip);
    }

    playDealerTurn(game, cardSupplier);

    List<PlannedSettlement> settlements = new ArrayList<>();
    for (BlackjackGame.PlayerState player : game.getPlayerStates()) {
      String playerName = player.getPlayerName();
      Bet bet = betsByPlayer.get(playerName);
      Chip chip = chipsByPlayer.get(playerName);
      Outcome outcome = determineOutcome(game, playerName);
      int payout = calculatePayout(outcome, player.getAction(), bet.getAmount());
      int updatedBalance;
      try {
        updatedBalance = Math.addExact(chip.getBalance(), payout);
      } catch (ArithmeticException exception) {
        return SettlementResult.failure(playerName + "のチップ残高が上限を超えます。");
      }
      settlements.add(new PlannedSettlement(player, bet, outcome, payout, updatedBalance));
    }

    for (PlannedSettlement settlement : settlements) {
      if (settlement.payout() == 0) {
        continue;
      }
      int updatedRows = chipMapper.updateBalance(
          settlement.player().getPlayerName(), settlement.updatedBalance());
      if (updatedRows != 1) {
        throw new IllegalStateException(
            settlement.player().getPlayerName() + "のチップ残高を更新できませんでした。");
      }
    }

    for (PlannedSettlement settlement : settlements) {
      settlement.player().setSettlement(settlement.outcome(), settlement.payout());
      settlement.bet().setSettled(true);
      if (settlement.outcome() != Outcome.LOSS
          || settlement.player().getAction() == BlackjackGame.Action.FOLD) {
        settlement.bet().setReturned(true);
      }
    }
    game.setStatus(BlackjackGame.GameStatus.FINISHED);
    return SettlementResult.ok();
  }

  private int calculatePayout(Outcome outcome, BlackjackGame.Action action, int betAmount) {
    if (action == BlackjackGame.Action.FOLD) {
      return betAmount / 2 + betAmount % 2;
    }
    return switch (outcome) {
      case BLACKJACK_WIN -> Math.multiplyExact(betAmount, 5) / 2;
      case WIN -> Math.multiplyExact(betAmount, 2);
      case PUSH -> betAmount;
      case LOSS -> 0;
    };
  }

  private record PlannedSettlement(
      BlackjackGame.PlayerState player,
      Bet bet,
      Outcome outcome,
      int payout,
      int updatedBalance) {
  }

  public record SettlementResult(boolean success, String message) {
    public static SettlementResult ok() {
      return new SettlementResult(true, null);
    }

    public static SettlementResult failure(String message) {
      return new SettlementResult(false, message);
    }
  }

  public boolean applyTimeout(BlackjackGame game, String playerName) {
    return game.applyTimeout(playerName, clock.instant(), ACTION_TIMEOUT);
  }

  public boolean applyTimeout(BlackjackGame game, String playerName, Instant now) {
    return game.applyTimeout(playerName, now, ACTION_TIMEOUT);
  }

  public static CardSupplier shuffledDeckSupplier() {
    List<Card> deck = createDeck();
    java.util.Collections.shuffle(deck);
    ArrayList<Card> cards = new ArrayList<>(deck);
    int[] index = { 0 };

    return () -> {
      if (index[0] >= cards.size()) {
        throw new IllegalStateException("カードが不足しています。");
      }
      return cards.get(index[0]++);
    };
  }

  public static List<Card> createDeck() {
    List<String> suits = List.of("SPADE", "HEART", "DIAMOND", "CLUB");
    List<String> ranks = List.of("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K");
    ArrayList<Card> deck = new ArrayList<>();

    for (String suit : suits) {
      for (String rank : ranks) {
        deck.add(new Card(rank, suit));
      }
    }
    return deck;
  }
}
