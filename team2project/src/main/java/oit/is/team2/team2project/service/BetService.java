package oit.is.team2.team2project.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import oit.is.team2.team2project.model.Bet;
import oit.is.team2.team2project.model.GameRoom;
import oit.is.team2.team2project.model.Player;

@Service
public class BetService {
  public static final List<Integer> BET_AMOUNTS = List.of(10, 50, 100);

  private final GameRoom gameRoom;
  private final Random random;

  @Autowired
  public BetService(GameRoom gameRoom) {
    this(gameRoom, new Random());
  }

  BetService(GameRoom gameRoom, Random random) {
    this.gameRoom = gameRoom;
    this.random = random;
  }

  public synchronized BetResult determineCommonBet() {
    int count = gameRoom.getPlayerCount();
    if (count < GameRoom.MIN_PLAYERS || count > GameRoom.MAX_PLAYERS) {
      return BetResult.failure("共通賭け金を決定するには2人以上4人以下の参加が必要です。");
    }

    int amount = BET_AMOUNTS.get(random.nextInt(BET_AMOUNTS.size()));
    ArrayList<Bet> bets = new ArrayList<>();
    for (Player player : gameRoom.getPlayers()) {
      bets.add(new Bet(player.getName(), amount));
    }
    gameRoom.setBets(bets);
    return BetResult.ok(amount);
  }

  public synchronized List<Bet> getBets() {
    return gameRoom.getBets();
  }

  public record BetResult(boolean success, int amount, String message) {
    public static BetResult ok(int amount) {
      return new BetResult(true, amount, null);
    }

    public static BetResult failure(String message) {
      return new BetResult(false, 0, message);
    }
  }
}
