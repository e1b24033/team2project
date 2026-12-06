package oit.is.team2.team2project.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BlackjackGame {
  public static final int MIN_PLAYERS = 2;
  public static final int MAX_PLAYERS = 4;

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

  public record Card(String rank, String suit) {
  }

  public static class PlayerState {
    private final String playerName;
    private final ArrayList<Card> hand = new ArrayList<>();
    private int score;
    private Action action = Action.WAITING;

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
  }

  private final Map<String, PlayerState> playerStates = new LinkedHashMap<>();
  private final ArrayList<Card> dealerHand = new ArrayList<>();
  private int dealerScore;
  private GameStatus status = GameStatus.WAITING;

  public BlackjackGame() {
  }

  public BlackjackGame(Collection<Player> players) {
    validatePlayerCount(players.size());
    for (Player player : players) {
      addPlayer(player);
    }
  }

  public static void validatePlayerCount(int playerCount) {
    if (playerCount < MIN_PLAYERS || playerCount > MAX_PLAYERS) {
      throw new IllegalArgumentException("参加者は2人以上4人以下である必要があります。");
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

  private PlayerState getRequiredPlayerState(String playerName) {
    PlayerState state = playerStates.get(playerName);
    if (state == null) {
      throw new IllegalArgumentException("参加プレイヤーではありません: " + playerName);
    }
    return state;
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
}
