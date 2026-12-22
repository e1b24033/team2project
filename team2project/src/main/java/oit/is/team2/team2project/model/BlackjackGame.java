package oit.is.team2.team2project.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BlackjackGame {
  public static final int MIN_PLAYERS = 2;
  public static final int MAX_PLAYERS = 4;
  public static final int MAX_ROUNDS = 7;

  public enum Action {
    WAITING,
    HIT,
    STAND,
    FOLD
  }

  public enum GameStatus {
    WAITING,
    IN_PROGRESS,
    FINISHED
  }

  public enum Outcome {
    BLACKJACK_WIN,
    WIN,
    PUSH,
    LOSS
  }

  public record Card(String rank, String suit) {
  }

  public static class PlayerState {
    private final String playerName;
    private final ArrayList<Card> hand = new ArrayList<>();
    private int score;
    private Action action = Action.WAITING;
    private Instant lastActionAt;
    private Outcome outcome;
    private int payout;

    public PlayerState(String playerName) {
      this.playerName = playerName;
    }

    public String getPlayerName() {
      return playerName;
    }

    public List<Card> getHand() {
      return List.copyOf(hand);
    }

    public void addCard(Card card) {
      hand.add(card);
    }

    public int getScore() {
      return score;
    }

    public void setScore(int score) {
      this.score = score;
    }

    public Action getAction() {
      return action;
    }

    public void setAction(Action action) {
      this.action = action;
    }

    public Instant getLastActionAt() {
      return lastActionAt;
    }

    public void setLastActionAt(Instant lastActionAt) {
      this.lastActionAt = lastActionAt;
    }

    public Outcome getOutcome() {
      return outcome;
    }

    public int getPayout() {
      return payout;
    }

    public boolean isSettled() {
      return outcome != null;
    }

    public void setSettlement(Outcome outcome, int payout) {
      this.outcome = outcome;
      this.payout = payout;
    }
  }

  private final Map<String, PlayerState> playerStates = new LinkedHashMap<>();
  private final ArrayList<Card> dealerHand = new ArrayList<>();
  private int dealerScore;
  private GameStatus status = GameStatus.WAITING;
  private int roundNumber = 1;

  public BlackjackGame() {
  }

  public BlackjackGame(Collection<Player> players, int roundNumber) {
    validateRoundNumber(roundNumber);
    validatePlayerCount(players.size());
    this.roundNumber = roundNumber;
    for (Player player : players) {
      addPlayer(player);
    }
  }

  public BlackjackGame(Collection<Player> players) {
    this(players, 1);
  }

  public static void validatePlayerCount(int playerCount) {
    if (playerCount < MIN_PLAYERS || playerCount > MAX_PLAYERS) {
      throw new IllegalArgumentException("参加者は2人以上4人以下である必要があります。");
    }
  }

  public static void validateRoundNumber(int roundNumber) {
    if (roundNumber < 1 || roundNumber > MAX_ROUNDS) {
      throw new IllegalArgumentException("ラウンド番号は1から7までで指定してください。");
    }
  }

  public void addPlayer(Player player) {
    if (playerStates.size() >= MAX_PLAYERS) {
      throw new IllegalStateException("参加者は4人までです。");
    }
    playerStates.putIfAbsent(player.getName(), new PlayerState(player.getName()));
  }

  public void addPlayer(String playerName) {
    if (playerStates.size() >= MAX_PLAYERS) {
      throw new IllegalStateException("参加者は4人までです。");
    }
    playerStates.putIfAbsent(playerName, new PlayerState(playerName));
  }

  public int getPlayerCount() {
    return playerStates.size();
  }

  public List<PlayerState> getPlayerStates() {
    return List.copyOf(playerStates.values());
  }

  public PlayerState getPlayerState(String playerName) {
    return playerStates.get(playerName);
  }

  public List<Card> getPlayerHand(String playerName) {
    PlayerState state = getRequiredPlayerState(playerName);
    return state.getHand();
  }

  public int getPlayerScore(String playerName) {
    return getRequiredPlayerState(playerName).getScore();
  }

  public Action getPlayerAction(String playerName) {
    return getRequiredPlayerState(playerName).getAction();
  }

  public void addCardToPlayer(String playerName, Card card) {
    getRequiredPlayerState(playerName).addCard(card);
  }

  public void setPlayerScore(String playerName, int score) {
    getRequiredPlayerState(playerName).setScore(score);
  }

  public void updateAction(String playerName, Action action) {
    getRequiredPlayerState(playerName).setAction(action);
  }

  public Instant getLastActionAt(String playerName) {
    return getRequiredPlayerState(playerName).getLastActionAt();
  }

  public void setLastActionAt(String playerName, Instant lastActionAt) {
    getRequiredPlayerState(playerName).setLastActionAt(lastActionAt);
  }

  public boolean isActionAllowed(String playerName) {
    if (status != GameStatus.IN_PROGRESS) {
      return false;
    }

    PlayerState state = getRequiredPlayerState(playerName);
    if (state.getScore() > 21
        || (state.getAction() != Action.WAITING && state.getAction() != Action.HIT)) {
      return false;
    }

    PlayerState currentPlayer = playerStates.values().stream()
        .filter(candidate -> candidate.getAction() == Action.WAITING
            || candidate.getAction() == Action.HIT)
        .filter(candidate -> candidate.getScore() <= 21)
        .findFirst()
        .orElse(null);

    return currentPlayer != null && currentPlayer.getPlayerName().equals(playerName);
  }

  public void recordAction(String playerName, Action action, Instant actionAt) {
    if (action != Action.HIT && action != Action.STAND && action != Action.FOLD) {
      throw new IllegalArgumentException("不正なプレイヤー操作です: " + action);
    }

    PlayerState state = getRequiredPlayerState(playerName);
    boolean currentPlayer = isCurrentPlayer(playerName);
    boolean burstAfterHit = action == Action.HIT && state.getScore() > 21 && currentPlayer;
    if (!isActionAllowed(playerName) && !burstAfterHit) {
      throw new IllegalStateException("追加操作を受け付けません: " + playerName);
    }

    state.setAction(action);
    state.setLastActionAt(actionAt);
  }

  private boolean isCurrentPlayer(String playerName) {
    PlayerState currentPlayer = playerStates.values().stream()
        .filter(candidate -> candidate.getAction() == Action.WAITING
            || candidate.getAction() == Action.HIT)
        .findFirst()
        .orElse(null);
    return currentPlayer != null && currentPlayer.getPlayerName().equals(playerName);
  }

  public boolean applyTimeout(String playerName, Instant now, java.time.Duration timeout) {
    PlayerState state = getRequiredPlayerState(playerName);
    if (!isActionAllowed(playerName) || state.getLastActionAt() == null) {
      return false;
    }
    if (java.time.Duration.between(state.getLastActionAt(), now).compareTo(timeout) >= 0) {
      state.setAction(Action.STAND);
      state.setLastActionAt(now);
      return true;
    }
    return false;
  }

  public boolean areAllPlayerActionsComplete() {
    return status == GameStatus.IN_PROGRESS && !playerStates.isEmpty()
        && playerStates.values().stream().allMatch(state -> state.getAction() == Action.STAND
            || state.getAction() == Action.FOLD
            || state.getScore() > 21);
  }

  public List<Card> getDealerHand() {
    return List.copyOf(dealerHand);
  }

  public void addCardToDealer(Card card) {
    dealerHand.add(card);
  }

  public int getDealerScore() {
    return dealerScore;
  }

  public void setDealerScore(int dealerScore) {
    this.dealerScore = dealerScore;
  }

  public GameStatus getStatus() {
    return status;
  }

  public void setStatus(GameStatus status) {
    this.status = status;
  }

  public int getRoundNumber() {
    return roundNumber;
  }

  public void nextRound() {
    if (roundNumber >= MAX_ROUNDS) {
      throw new IllegalStateException("これ以上ラウンドを進めることはできません。");
    }
    roundNumber++;
  }

  private PlayerState getRequiredPlayerState(String playerName) {
    PlayerState state = playerStates.get(playerName);
    if (state == null) {
      throw new IllegalArgumentException("参加プレイヤーではありません: " + playerName);
    }
    return state;
  }

  public static boolean isBlackjack(List<Card> hand) {
    return hand.size() == 2 && calculateScore(hand) == 21;
  }

  public static int calculateScore(List<Card> hand) {
    int score = 0;
    int aceCount = 0;

    for (Card card : hand) {
      switch (card.rank()) {
        case "A" -> {
          score += 11;
          aceCount++;
        }
        case "K", "Q", "J" -> score += 10;
        default -> score += Integer.parseInt(card.rank());
      }
    }

    while (score > 21 && aceCount > 0) {
      score -= 10;
      aceCount--;
    }
    return score;
  }

  public boolean isFinalRound() {
    return roundNumber == MAX_ROUNDS;
  }
}
