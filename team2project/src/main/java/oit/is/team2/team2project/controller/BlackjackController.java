package oit.is.team2.team2project.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import oit.is.team2.team2project.model.BlackjackGame;
import oit.is.team2.team2project.model.Player;
import oit.is.team2.team2project.service.BlackjackService;
import oit.is.team2.team2project.service.GameRoomService;

// Issue #25: ゲーム画面の画像ボタンから呼ぶ操作API。
// ルール処理は BlackjackService に任せ、ここでは呼び出しと結果のJSON化だけを行う。
@RestController
public class BlackjackController {
  private final GameRoomService gameRoomService;
  private final BlackjackService blackjackService;
  private final BlackjackService.CardSupplier cardSupplier;
  private BlackjackGame game;

  public BlackjackController(GameRoomService gameRoomService, BlackjackService blackjackService) {
    this.gameRoomService = gameRoomService;
    this.blackjackService = blackjackService;
    this.cardSupplier = BlackjackService.shuffledDeckSupplier();
  }

  @GetMapping("/game/state")
  public synchronized GameState state() {
    ensureGame();
    return toGameState(game);
  }

  @PostMapping("/game/hit")
  public synchronized GameState hit(@RequestParam(required = false) String playerName) {
    ensureGame();
    blackjackService.hit(game, resolvePlayerName(playerName), cardSupplier);
    return toGameState(game);
  }

  @PostMapping("/game/stand")
  public synchronized GameState stand(@RequestParam(required = false) String playerName) {
    ensureGame();
    blackjackService.stand(game, resolvePlayerName(playerName));
    return toGameState(game);
  }

  @PostMapping("/game/fold")
  public synchronized GameState fold(@RequestParam(required = false) String playerName) {
    ensureGame();
    blackjackService.fold(game, resolvePlayerName(playerName));
    return toGameState(game);
  }

  // 受け付けられない操作は 409 と理由を返し、画面側でエラー表示できるようにする。
  @ExceptionHandler({ IllegalStateException.class, IllegalArgumentException.class })
  public ResponseEntity<ErrorResponse> handleRejectedAction(RuntimeException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(exception.getMessage()));
  }

  private void ensureGame() {
    if (game != null) {
      return;
    }

    List<Player> players = gameRoomService.getPlayers();
    if (players.size() < BlackjackGame.MIN_PLAYERS) {
      throw new IllegalStateException("ゲームを開始するには参加者が不足しています。");
    }
    game = blackjackService.dealInitialCards(players, cardSupplier);
  }

  // プレイヤー名の指定がなければ、まだ操作できる最初のプレイヤーを対象にする。
  private String resolvePlayerName(String playerName) {
    if (playerName != null && !playerName.isBlank()) {
      if (game.getPlayerState(playerName) == null) {
        throw new IllegalArgumentException("参加プレイヤーではありません: " + playerName);
      }
      return playerName;
    }

    for (BlackjackGame.PlayerState player : game.getPlayerStates()) {
      if (game.isActionAllowed(player.getPlayerName())) {
        return player.getPlayerName();
      }
    }
    throw new IllegalStateException("操作可能なプレイヤーがいません。");
  }

  private GameState toGameState(BlackjackGame source) {
    List<PlayerState> players = source.getPlayerStates().stream()
        .map(player -> new PlayerState(
            player.getPlayerName(),
            player.getHand(),
            player.getScore(),
            player.getAction().name(),
            player.getOutcome() == null ? null : player.getOutcome().name(),
            player.getPayout(),
            source.isActionAllowed(player.getPlayerName()),
            // Issue #59: 支払い・返却・精算後の値を表示するため、毎回DBの残高を読む
            gameRoomService.getBalance(player.getPlayerName())))
        .toList();

    return new GameState(
        source.getStatus().name(),
        source.getDealerHand(),
        source.getDealerScore(),
        players);
  }

  public record GameState(
      String status,
      List<BlackjackGame.Card> dealerHand,
      int dealerScore,
      List<PlayerState> playerStates) {
  }

  public record PlayerState(
      String playerName,
      List<BlackjackGame.Card> hand,
      int score,
      String action,
      String outcome,
      int payout,
      boolean actionAllowed,
      Integer balance) {
  }

  public record ErrorResponse(String message) {
  }
}
