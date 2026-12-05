package oit.is.team2.team2project.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import oit.is.team2.team2project.model.Bet;
import oit.is.team2.team2project.model.Chip;
import oit.is.team2.team2project.model.ChipMapper;
import oit.is.team2.team2project.model.GameRoom;
import oit.is.team2.team2project.model.Player;

@Service
public class BetService {
  public static final List<Integer> BET_AMOUNTS = List.of(10, 50, 100);

  private final GameRoom gameRoom;
  private final Random random;
  private final ChipMapper chipMapper;

  @Autowired
  public BetService(GameRoom gameRoom, ChipMapper chipMapper) {
    this(gameRoom, chipMapper, new Random());
  }

  BetService(GameRoom gameRoom, Random random) {
    this(gameRoom, null, random);
  }

  BetService(GameRoom gameRoom, ChipMapper chipMapper, Random random) {
    this.gameRoom = gameRoom;
    this.chipMapper = chipMapper;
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

  @Transactional
  public synchronized BetResult payCommonBet() {
    List<Bet> bets = gameRoom.getBets();
    if (bets.isEmpty()) {
      return BetResult.failure("支払う共通賭け金が決定されていません。");
    }
    if (chipMapper == null) {
      return BetResult.failure("チップ残高を更新できません。");
    }

    for (Bet bet : bets) {
      Chip chip = chipMapper.selectByPlayerName(bet.getPlayerName());
      if (chip == null) {
        return BetResult.failure(bet.getPlayerName() + "のチップ残高が登録されていません。");
      }
      if (chip.getBalance() < bet.getAmount()) {
        return BetResult.failure(bet.getPlayerName() + "のチップ残高が不足しています。");
      }
    }

    for (Bet bet : bets) {
      Chip chip = chipMapper.selectByPlayerName(bet.getPlayerName());
      int updatedRows = chipMapper.updateBalance(
          bet.getPlayerName(), chip.getBalance() - bet.getAmount());
      if (updatedRows != 1) {
        throw new IllegalStateException(bet.getPlayerName() + "のチップ残高を更新できませんでした。");
      }
    }

    for (Bet bet : bets) {
      bet.setPaid(true);
    }
    return BetResult.ok(bets.get(0).getAmount());
  }

  @Transactional
  public synchronized BetResult refundHalfBet(String playerName) {
    if (chipMapper == null) {
      return BetResult.failure("チップ残高を更新できません。");
    }

    Bet bet = gameRoom.getBets().stream()
        .filter(candidate -> Objects.equals(candidate.getPlayerName(), playerName))
        .findFirst()
        .orElse(null);
    if (bet == null) {
      return BetResult.failure("返却対象の賭け情報がありません。");
    }
    if (!bet.isPaid() || bet.isReturned()) {
      return BetResult.failure("賭け金は未払い、または返却済みです。");
    }

    Chip chip = chipMapper.selectByPlayerName(playerName);
    if (chip == null) {
      return BetResult.failure("チップ残高が登録されていません。");
    }

    int amount = bet.getAmount();
    int refundAmount = amount / 2 + amount % 2;
    int updatedBalance;
    try {
      updatedBalance = Math.addExact(chip.getBalance(), refundAmount);
    } catch (ArithmeticException exception) {
      return BetResult.failure("チップ残高が上限を超えます。");
    }

    int updatedRows = chipMapper.updateBalance(playerName, updatedBalance);
    if (updatedRows != 1) {
      return BetResult.failure("チップ残高を更新できませんでした。");
    }

    bet.setReturned(true);
    return BetResult.ok(refundAmount);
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
