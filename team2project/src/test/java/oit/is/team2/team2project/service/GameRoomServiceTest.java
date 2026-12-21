package oit.is.team2.team2project.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import oit.is.team2.team2project.model.Chip;
import oit.is.team2.team2project.model.ChipMapper;
import oit.is.team2.team2project.model.GameRoom;
import oit.is.team2.team2project.model.Player;

class GameRoomServiceTest {

  // DBの代わりにメモリ上で残高を保持する ChipMapper
  private static class InMemoryChipMapper implements ChipMapper {
    final Map<String, Integer> balances = new HashMap<>();
    int insertCount = 0;

    @Override
    public int insertChip(Chip chip) {
      insertCount++;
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
  }

  // Issue #59 AC1: 初めて参加すると初期残高500が保存される
  @Test
  void joinRegistersInitialBalanceForNewPlayer() {
    InMemoryChipMapper chipMapper = new InMemoryChipMapper();
    GameRoomService service = new GameRoomService(new GameRoom(), chipMapper);

    service.join("alice");

    assertEquals(500, GameRoomService.INITIAL_BALANCE);
    assertEquals(500, chipMapper.balances.get("alice"));
    assertEquals(1, chipMapper.insertCount);
  }

  // Issue #59 リスク対策: 同名で再参加しても保存済みの残高を上書きしない
  @Test
  void joinKeepsStoredBalanceWhenPlayerRejoins() {
    InMemoryChipMapper chipMapper = new InMemoryChipMapper();
    chipMapper.balances.put("alice", 320);
    GameRoomService service = new GameRoomService(new GameRoom(), chipMapper);

    service.join("alice");

    assertEquals(320, chipMapper.balances.get("alice"));
    assertEquals(0, chipMapper.insertCount);
  }

  // Issue #59 AC2/AC3: 保存済みの最新残高を取得できる。未登録なら null
  @Test
  void getBalanceReturnsStoredBalance() {
    InMemoryChipMapper chipMapper = new InMemoryChipMapper();
    GameRoomService service = new GameRoomService(new GameRoom(), chipMapper);
    service.join("alice");
    chipMapper.updateBalance("alice", 450);

    assertEquals(450, service.getBalance("alice"));
    assertNull(service.getBalance("bob"));
  }

  @Test
  void joinAddsJoinedPlayerToRoom() {
    GameRoom room = new GameRoom();
    GameRoomService service = new GameRoomService(room);

    Player player = service.join("alice");

    assertEquals("alice", player.getName());
    assertTrue(player.isJoined());
    assertEquals(1, room.getPlayerCount());
  }

  @Test
  void getPlayersReturnsPlayersInJoinOrder() {
    GameRoomService service = new GameRoomService(new GameRoom());
    service.join("alice");
    service.join("bob");

    List<String> names = service.getPlayers().stream().map(Player::getName).toList();

    assertEquals(List.of("alice", "bob"), names);
  }

  @Test
  void joinRejectsWhenRoomIsFull() {
    GameRoom room = new GameRoom();
    GameRoomService service = new GameRoomService(room);
    service.join("alice");
    service.join("bob");
    service.join("carol");
    service.join("dave");

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.join("erin"));

    assertEquals("満員です。これ以上参加できません。", exception.getMessage());
    assertEquals(4, room.getPlayerCount());
  }

  @Test
  void canStartReturnsFalseWhenBelowMinimumPlayers() {
    GameRoomService service = new GameRoomService(new GameRoom());
    service.join("alice");

    assertFalse(service.canStart());
  }

  @Test
  void getPlayersReturnsUnmodifiableList() {
    GameRoom room = new GameRoom();
    GameRoomService service = new GameRoomService(room);
    service.join("alice");

    assertThrows(UnsupportedOperationException.class,
        () -> service.getPlayers().add(new Player("mallory")));
    assertEquals(1, room.getPlayerCount());
  }

  // Issue #70 AC2: 同じプレイヤー名は重複登録しない
  @Test
  void joinRejectsDuplicatePlayerName() {
    GameRoom room = new GameRoom();
    GameRoomService service = new GameRoomService(room);
    service.join("alice");

    IllegalStateException exception = assertThrows(IllegalStateException.class,
        () -> service.join("alice"));

    assertEquals("このプレイヤー名はすでに参加しています。", exception.getMessage());
    assertEquals(1, room.getPlayerCount());
  }
}
