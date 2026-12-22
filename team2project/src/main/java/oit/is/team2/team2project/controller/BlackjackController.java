package oit.is.team2.team2project.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpSession;
import oit.is.team2.team2project.model.BlackjackGame;
import oit.is.team2.team2project.model.Player;
import oit.is.team2.team2project.model.Bet;
import oit.is.team2.team2project.service.BlackjackService;
import oit.is.team2.team2project.service.GameRoomService;
import oit.is.team2.team2project.service.BetService;

// Issue #25: ゲーム画面の画像ボタンから呼ぶ操作API。
// ルール処理は BlackjackService に任せ、ここでは呼び出しと結果のJSON化だけを行う。
@RestController
public class BlackjackController {
  private final GameRoomService gameRoomService;
  private final BlackjackService blackjackService;
  private final BetService betService;
  private final BlackjackService.CardSupplier cardSupplier;
  private BlackjackGame game;

  public BlackjackController(GameRoomService gameRoomService, BlackjackService blackjackService,
      BetService betService) {
    this.gameRoomService = gameRoomService;
    this.blackjackService = blackjackService;
    this.betService = betService;
    this.cardSupplier = BlackjackService.shuffledDeckSupplier();
  }

  @PostMapping("/game/bet")
  public synchronized GameState bet(@RequestParam(required = false) String playerName,
      @RequestParam Integer amount, HttpSession session) {
    ensureGame();
    String bettingPlayerName = resolveBetPlayerName(playerName, session);
    BetService.BetResult result = betService.payPlayerBet(bettingPlayerName, amount);
    if (!result.success()) {
      throw new IllegalArgumentException(result.message());
    }
    return toGameState(game, session);
  }

  @GetMapping("/game/state")
  public synchronized GameState state(HttpSession session) {
    ensureGame();
    return toGameState(game, session);
  }

  @PostMapping("/game/hit")
  public synchronized GameState hit(@RequestParam(required = false) String playerName, HttpSession session) {
    ensureGame();
    ensureBettingComplete();
    blackjackService.hit(game, resolveActionPlayerName(playerName, session), cardSupplier);
    settleRoundIfComplete();
    return toGameState(game, session);
  }

  @PostMapping("/game/stand")
  public synchronized GameState stand(@RequestParam(required = false) String playerName, HttpSession session) {
    ensureGame();
    ensureBettingComplete();
    blackjackService.stand(game, resolveActionPlayerName(playerName, session));
    settleRoundIfComplete();
    return toGameState(game, session);
  }

  @PostMapping("/game/fold")
  public synchronized GameState fold(@RequestParam(required = false) String playerName, HttpSession session) {
    ensureGame();
    ensureBettingComplete();
    blackjackService.fold(game, resolveActionPlayerName(playerName, session));
    settleRoundIfComplete();
    return toGameState(game, session);
  }

  @PostMapping("/game/settle")
  public synchronized GameState settle(HttpSession session) {
    ensureGame();
    ensureBettingComplete();
    BlackjackService.SettlementResult result = blackjackService.settle(game, cardSupplier);
    if (!result.success()) {
      throw new IllegalStateException(result.message());
    }
    return toGameState(game, session);
  }

  @PostMapping("/game/next-round")
  public synchronized GameState nextRound(HttpSession session) {
    ensureGame();
    if (game == null) {
      throw new IllegalStateException("ゲームが開始されていません。");
    }
    if (game.getStatus() != BlackjackGame.GameStatus.FINISHED) {
      throw new IllegalStateException("ラウンド精算が完了していません。");
    }
    if (game.getRoundNumber() >= BlackjackGame.MAX_ROUNDS) {
      throw new IllegalStateException("最終ラウンドのため次ラウンドは開始できません。");
    }

    BetService.BetResult bonusResult = betService.grantRoundBonus();
    if (!bonusResult.success()) {
      throw new IllegalStateException(bonusResult.message());
    }

    BetService.BetResult resetResult = betService.resetForNextRound();
    if (!resetResult.success()) {
      throw new IllegalStateException(resetResult.message());
    }

    game = blackjackService.dealInitialCards(
        gameRoomService.getPlayers(), cardSupplier, game.getRoundNumber() + 1);
    return toGameState(game, session);
  }

  // 受け付けられない操作は 409 と理由を返し、画面側でエラー表示できるようにする。
  @ExceptionHandler({ IllegalStateException.class, IllegalArgumentException.class })
  public ResponseEntity<ErrorResponse> handleRejectedAction(RuntimeException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(exception.getMessage()));
  }

  @ExceptionHandler(UnauthorizedActionException.class)
  public ResponseEntity<ErrorResponse> handleUnauthorizedAction(UnauthorizedActionException exception) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResponse(exception.getMessage()));
  }

  private void ensureGame() {
    if (game != null) {
      return;
    }

    List<Player> players = gameRoomService.getPlayers();
    if (players.size() < BlackjackGame.MIN_PLAYERS) {
      throw new IllegalStateException("ゲームを開始するには参加者が不足しています。");
    }
    // Issue #64: ラウンド開始時に全プレイヤーへ50チップを付与してから掛け金フェーズに入る。
    // 付与に失敗した場合はゲームを作らず、次の呼び出しで再度開始を試みる。
    BetService.BetResult bonusResult = betService.grantRoundBonus();
    if (!bonusResult.success()) {
      throw new IllegalStateException(bonusResult.message());
    }
    game = blackjackService.dealInitialCards(players, cardSupplier);
    BetService.BetResult betResult = betService.initializePlayerBets();
    if (!betResult.success()) {
      throw new IllegalStateException(betResult.message());
    }
  }

  private void ensureBettingComplete() {
    if (!betService.areAllBetsPaid()) {
      throw new IllegalStateException("全てのプレイヤーが掛け金を支払うまで操作できません。");
    }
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

  private String resolveActionPlayerName(String playerName, HttpSession session) {
    String sessionPlayerName = session == null
        ? null
        : (String) session.getAttribute("playerName");

    if (sessionPlayerName == null) {
      throw new UnauthorizedActionException("プレイヤー名が紐付いていません。");
    }

    if (game.getPlayerState(sessionPlayerName) == null) {
      throw new IllegalArgumentException("参加プレイヤーではありません: " + sessionPlayerName);
    }

    if (playerName != null && !playerName.isBlank() && !sessionPlayerName.equals(playerName)) {
      throw new IllegalStateException("操作できるのはセッションに紐付いたプレイヤーだけです。");
    }

    if (!game.isActionAllowed(sessionPlayerName)) {
      throw new IllegalStateException("手番ではありません: " + sessionPlayerName);
    }

    return sessionPlayerName;
  }

  private String resolveBetPlayerName(String playerName, HttpSession session) {
    String sessionPlayerName = session == null
        ? null
        : (String) session.getAttribute("playerName");

    if (sessionPlayerName == null) {
      throw new UnauthorizedActionException("プレイヤー名が紐付いていません。");
    }

    if (game.getPlayerState(sessionPlayerName) == null) {
      throw new IllegalArgumentException("参加プレイヤーではありません: " + sessionPlayerName);
    }

    if (playerName != null && !playerName.isBlank() && !sessionPlayerName.equals(playerName)) {
      throw new IllegalStateException("操作できるのはセッションに紐付いたプレイヤーだけです。");
    }

    return sessionPlayerName;
  }

  private GameState toGameState(BlackjackGame source) {
    return toGameState(source, null);
  }

  private GameState toGameState(BlackjackGame source, HttpSession session) {
    String sessionPlayerName = session == null
        ? null
        : (String) session.getAttribute("playerName");
    boolean bettingPhase = !betService.areAllBetsPaid();
    String currentBetPlayerName = betService.getCurrentBetPlayerName();

    List<PlayerState> players = source.getPlayerStates().stream()
        .map(player -> {
          Bet bet = betService.getBets().stream()
              .filter(candidate -> candidate.getPlayerName().equals(player.getPlayerName()))
              .findFirst()
              .orElse(null);
          return new PlayerState(
              player.getPlayerName(),
              player.getHand(),
              player.getScore(),
              player.getAction().name(),
              player.getOutcome() == null ? null : player.getOutcome().name(),
              player.getPayout(),
              sessionPlayerName != null
                  && sessionPlayerName.equals(player.getPlayerName())
                  && source.isActionAllowed(player.getPlayerName()),
              bettingPhase
                  && bet != null
                  && !bet.isPaid()
                  && sessionPlayerName != null
                  && sessionPlayerName.equals(player.getPlayerName())
                  && sessionPlayerName.equals(currentBetPlayerName),
              gameRoomService.getBalance(player.getPlayerName()),
              bet == null ? null : bet.getAmount(),
              bet != null && bet.isPaid());
        })
        .toList();

    return new GameState(
        source.getStatus().name(),
        source.getDealerHand(),
        source.getDealerScore(),
        source.getRoundNumber(),
        BlackjackGame.MAX_ROUNDS,
        source.isFinalRound(),
        bettingPhase,
        currentBetPlayerName,
        players);
  }

  private void settleRoundIfComplete() {
    if (!game.areAllPlayerActionsComplete()) {
      return;
    }
    BlackjackService.SettlementResult result = blackjackService.settle(game, cardSupplier);
    if (!result.success()) {
      throw new IllegalStateException(result.message());
    }
  }

  public record GameState(
      String status,
      List<BlackjackGame.Card> dealerHand,
      int dealerScore,
      int roundNumber,
      int maxRounds,
      boolean finalRound,
      boolean bettingPhase,
      String currentBetPlayerName,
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
      boolean betActionAllowed,
      Integer balance,
      Integer betAmount,
      boolean betPaid) {
  }

  public record ErrorResponse(String message) {
  }

  private static class UnauthorizedActionException extends RuntimeException {
    UnauthorizedActionException(String message) {
      super(message);
    }
  }
}
