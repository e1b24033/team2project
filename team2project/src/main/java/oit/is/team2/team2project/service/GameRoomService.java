package oit.is.team2.team2project.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import oit.is.team2.team2project.model.Chip;
import oit.is.team2.team2project.model.ChipMapper;
import oit.is.team2.team2project.model.GameRoom;
import oit.is.team2.team2project.model.Player;

// 参加者状態はメモリ上の GameRoom（アプリ全体で1つ）で管理する。
// 複数の利用者が同時に参加しても一覧が壊れないよう、操作を synchronized にする。
@Service
public class GameRoomService {
  public static final int INITIAL_BALANCE = 500;

  private final GameRoom gameRoom;
  private final ChipMapper chipMapper;

  public GameRoomService(GameRoom gameRoom) {
    this(gameRoom, null);
  }

  @Autowired
  public GameRoomService(GameRoom gameRoom, ChipMapper chipMapper) {
    this.gameRoom = gameRoom;
    this.chipMapper = chipMapper;
  }

  public synchronized Player join(String name) {
    boolean duplicate = gameRoom.getPlayers().stream()
        .anyMatch(player -> player.getName().equals(name));
    if (duplicate) {
      throw new IllegalStateException("このプレイヤー名はすでに参加しています。");
    }
    if (gameRoom.getPlayerCount() >= GameRoom.MAX_PLAYERS) {
      throw new IllegalStateException("満員です。これ以上参加できません。");
    }

    Player player = new Player(name);
    gameRoom.addPlayer(player);
    registerInitialChip(name);
    return player;
  }

  // Issue #59: 初めて参加するプレイヤーだけ初期残高を登録する。
  // 同名で再参加した場合は保存済みの残高を上書きしない。
  private void registerInitialChip(String name) {
    if (chipMapper == null || chipMapper.selectByPlayerName(name) != null) {
      return;
    }
    chipMapper.insertChip(new Chip(name, INITIAL_BALANCE));
  }

  // 保存済みの残高を返す。未登録またはDBを使わない構成では null を返す。
  public Integer getBalance(String playerName) {
    if (chipMapper == null) {
      return null;
    }
    Chip chip = chipMapper.selectByPlayerName(playerName);
    return chip == null ? null : chip.getBalance();
  }

  public synchronized boolean canStart() {
    return gameRoom.canStart();
  }

  public synchronized StartResult startGame() {
    if (gameRoom.isStarted()) {
      return StartResult.failure("すでにゲームは開始されています。");
    }
    if (gameRoom.getPlayerCount() < GameRoom.MIN_PLAYERS) {
      return StartResult.failure("ゲームを開始するには2人以上の参加が必要です。");
    }
    gameRoom.setStarted(true);
    return StartResult.ok();
  }

  public synchronized boolean isStarted() {
    return gameRoom.isStarted();
  }

  public record StartResult(boolean success, String message) {
    public static StartResult ok() {
      return new StartResult(true, null);
    }

    public static StartResult failure(String message) {
      return new StartResult(false, message);
    }
  }

  // 呼び出し側が一覧を直接書き換えないよう、コピーを返す
  public synchronized List<Player> getPlayers() {
    return List.copyOf(gameRoom.getPlayers());
  }
}
