package oit.is.team2.team2project.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;

import oit.is.team2.team2project.model.ChipMapper;
import oit.is.team2.team2project.service.GameRoomService;
import oit.is.team2.team2project.service.BetService;

// Issue #25: 画像ボタンから呼ぶ操作API。CSRFトークンなしのPOSTが通ることも確かめる。
// 参加者とゲーム状態はアプリ全体で共有されるため、テストごとにコンテキストを作り直す。
// (AFTER_EACH にして、ほかのテストクラスへ参加者を残さない)
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BlackjackControllerTest {

  @Autowired
  MockMvc mockMvc;

  @Autowired
  GameRoomService gameRoomService;

  @Autowired
  ChipMapper chipMapper;

  @Autowired
  BetService betService;

  private void joinTwoPlayers() {
    gameRoomService.join("alice");
    gameRoomService.join("bob");
  }

  private void joinTwoPlayersWithPaidBets() {
    joinTwoPlayers();
    betService.initializePlayerBets();
    betService.payPlayerBet("alice", 10);
    betService.payPlayerBet("bob", 10);
  }

  private void payAnteToBothPlayers() {
    betService.payPlayerBet("alice", 100);
    betService.payPlayerBet("bob", 100);
  }

  private MockHttpSession sessionFor(String playerName) {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute("playerName", playerName);
    return session;
  }

  // AC1: ヒットで手札が1枚増え、得点が返る
  @Test
  void hitAddsCardAndReturnsScore() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(get("/game/state").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
        .andExpect(jsonPath("$.playerStates[0].hand.length()").value(2))
        .andExpect(jsonPath("$.playerStates[0].actionAllowed").value(true));

    mockMvc.perform(post("/game/hit").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].hand.length()").value(3))
        .andExpect(jsonPath("$.playerStates[0].score").isNumber())
        .andExpect(jsonPath("$.playerStates[0].action").value("HIT"));
  }

  // AC1: プレイヤー名なしの送信(画面からの送信)でも、操作できる最初のプレイヤーが対象になる
  @Test
  void hitWithoutPlayerNameTargetsFirstActivePlayer() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(post("/game/hit").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].action").value("HIT"))
        .andExpect(jsonPath("$.playerStates[1].action").value("WAITING"));
  }

  // AC2: スタンドで状態が更新され、以後は操作不可になる
  @Test
  void standUpdatesActionAndDisallowsFurtherActions() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].action").value("STAND"))
        .andExpect(jsonPath("$.playerStates[0].actionAllowed").value(false));
  }

  // AC2: フォールドで状態が更新される
  @Test
  void foldUpdatesAction() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk());

    mockMvc.perform(post("/game/fold").param("playerName", "bob").session(sessionFor("bob")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[1].action").value("FOLD"));
  }

  // リスク対策: 受け付けられない操作は 409 と理由を返す(500にしない)
  @Test
  void rejectedActionReturnsConflictWithMessage() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk());

    mockMvc.perform(post("/game/hit").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").isString());
  }

  @Test
  void unknownPlayerReturnsConflict() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(post("/game/hit").param("playerName", "carol").session(sessionFor("carol")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("参加プレイヤーではありません: carol"));
  }

  @Test
  void stateWithTooFewPlayersReturnsConflict() throws Exception {
    gameRoomService.join("alice");
    mockMvc.perform(get("/game/state"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("ゲームを開始するには参加者が不足しています。"));
  }

  // Issue #59 AC1/AC2: 参加したプレイヤーごとに持ち金が状態に含まれる
  // Issue #64 AC1/AC2: 初期持ち金500にラウンド1開始時の50チップが加算され550になる
  @Test
  void stateIncludesInitialBalanceForEachPlayer() throws Exception {
    joinTwoPlayers();
    mockMvc.perform(get("/game/state"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].playerName").value("alice"))
        .andExpect(jsonPath("$.playerStates[0].balance").value(550))
        .andExpect(jsonPath("$.playerStates[1].playerName").value("bob"))
        .andExpect(jsonPath("$.playerStates[1].balance").value(550));
  }

  // Issue #64: ラウンド開始の付与は1ラウンドにつき1回だけで、状態の再取得では重ねて付与しない
  @Test
  void roundBonusIsGrantedOnlyOncePerRound() throws Exception {
    joinTwoPlayers();
    mockMvc.perform(get("/game/state"))
        .andExpect(jsonPath("$.playerStates[0].balance").value(550));
    mockMvc.perform(get("/game/state"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].balance").value(550))
        .andExpect(jsonPath("$.playerStates[1].balance").value(550));
  }

  // Issue #64 AC4: 付与後の残高が掛け金上限になり、上限を超える掛け金は拒否される
  @Test
  void betLimitIsBalanceAfterRoundBonus() throws Exception {
    MockHttpSession aliceSession = sessionFor("alice");
    joinTwoPlayers();

    mockMvc.perform(post("/game/bet").param("amount", "551").session(aliceSession))
        .andExpect(status().isConflict());

    mockMvc.perform(post("/game/bet").param("amount", "550").session(aliceSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].balance").value(0))
        .andExpect(jsonPath("$.playerStates[0].betAmount").value(550))
        .andExpect(jsonPath("$.playerStates[0].betPaid").value(true));
  }

  // Issue #59 AC3: 支払い・返却・精算で残高が更新されたあとの再取得では更新後の値が返る
  @Test
  void stateReflectsUpdatedBalance() throws Exception {
    joinTwoPlayers();
    mockMvc.perform(get("/game/state"))
        .andExpect(jsonPath("$.playerStates[0].balance").value(550));

    chipMapper.updateBalance("alice", 400);
    chipMapper.updateBalance("bob", 650);

    mockMvc.perform(get("/game/state"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].balance").value(400))
        .andExpect(jsonPath("$.playerStates[1].balance").value(650));
  }

  @Test
  void playerCanPayBetWithinBalanceAndOutOfTurnIsRejected() throws Exception {
    MockHttpSession aliceSession = sessionFor("alice");
    MockHttpSession bobSession = sessionFor("bob");
    gameRoomService.join("alice");
    gameRoomService.join("bob");
    betService.initializePlayerBets();

    mockMvc.perform(post("/game/bet").param("playerName", "bob").param("amount", "10")
        .session(bobSession))
        .andExpect(status().isConflict());

    mockMvc.perform(post("/game/bet").param("playerName", "alice").param("amount", "551")
        .session(aliceSession))
        .andExpect(status().isConflict());

    mockMvc.perform(get("/game/state").session(aliceSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentBetPlayerName").value("alice"))
        .andExpect(jsonPath("$.playerStates[0].balance").value(550))
        .andExpect(jsonPath("$.playerStates[0].betPaid").value(false));

    mockMvc.perform(post("/game/bet").param("amount", "10").session(aliceSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bettingPhase").value(true))
        .andExpect(jsonPath("$.currentBetPlayerName").value("bob"))
        .andExpect(jsonPath("$.playerStates[0].balance").value(540))
        .andExpect(jsonPath("$.playerStates[1].balance").value(550))
        .andExpect(jsonPath("$.playerStates[0].betActionAllowed").value(false));

    mockMvc.perform(get("/game/state").session(bobSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentBetPlayerName").value("bob"))
        .andExpect(jsonPath("$.playerStates[1].betActionAllowed").value(true));
  }

  @Test
  void betActionAllowedIsLimitedToCurrentPlayerSession() throws Exception {
    joinTwoPlayers();
    betService.initializePlayerBets();

    mockMvc.perform(get("/game/state").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].betActionAllowed").value(true))
        .andExpect(jsonPath("$.playerStates[1].betActionAllowed").value(false));

    mockMvc.perform(get("/game/state").session(sessionFor("bob")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].betActionAllowed").value(false))
        .andExpect(jsonPath("$.playerStates[1].betActionAllowed").value(false));
  }

  @Test
  void betPaymentRejectsImpersonationAndUnlinkedSessionsWithoutChangingState() throws Exception {
    joinTwoPlayers();
    betService.initializePlayerBets();

    mockMvc.perform(post("/game/bet").param("playerName", "bob").param("amount", "10")
        .session(sessionFor("alice")))
        .andExpect(status().isConflict());

    mockMvc.perform(post("/game/bet").param("amount", "10").session(new MockHttpSession()))
        .andExpect(status().isUnauthorized());

    mockMvc.perform(get("/game/state").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentBetPlayerName").value("alice"))
        .andExpect(jsonPath("$.playerStates[0].balance").value(550))
        .andExpect(jsonPath("$.playerStates[1].balance").value(550))
        .andExpect(jsonPath("$.playerStates[0].betPaid").value(false))
        .andExpect(jsonPath("$.playerStates[1].betPaid").value(false));
  }

  @Test
  void cardOperationIsRejectedUntilAllBetsArePaid() throws Exception {
    gameRoomService.join("alice");
    gameRoomService.join("bob");
    betService.initializePlayerBets();

    mockMvc.perform(post("/game/hit").param("playerName", "alice"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("全てのプレイヤーが掛け金を支払うまで操作できません。"));

    betService.payPlayerBet("alice", 10);
    betService.payPlayerBet("bob", 10);

    mockMvc.perform(get("/game/state").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bettingPhase").value(false))
        .andExpect(jsonPath("$.playerStates[0].betActionAllowed").value(false));

    mockMvc.perform(post("/game/hit").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk());
  }

  @Test
  void unauthorizedAccessReturnsUnauthorized() throws Exception {
    joinTwoPlayersWithPaidBets();

    mockMvc.perform(post("/game/hit").param("playerName", "alice").session(sessionFor("bob")))
        .andExpect(status().isConflict());

    mockMvc.perform(post("/game/hit").param("playerName", "charlie"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void playerActionWithSession() throws Exception {
    joinTwoPlayersWithPaidBets();

    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].action").value("STAND"));

    mockMvc.perform(post("/game/stand").param("playerName", "bob").session(sessionFor("bob")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[1].action").value("STAND"))
        .andExpect(jsonPath("$.playerStates[1].actionAllowed").value(false));
  }

  @Test
  void stateWithSession() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(get("/game/state").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
        .andExpect(jsonPath("$.playerStates[0].hand.length()").value(2))
        .andExpect(jsonPath("$.playerStates[0].actionAllowed").value(true));
  }

  @Test
  void standUpdatesActionAndDisallowsFurtherActionsWithSession() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.playerStates[0].action").value("STAND"))
        .andExpect(jsonPath("$.playerStates[0].actionAllowed").value(false));
  }

  @Test
  void separateBrowserSessionsRejectOutOfTurnAndUnlinkedActions() throws Exception {
    MockHttpSession aliceSession = sessionFor("alice");
    MockHttpSession bobSession = sessionFor("bob");

    gameRoomService.join("alice");
    gameRoomService.join("bob");

    betService.initializePlayerBets();
    betService.payPlayerBet("alice", 10);
    betService.payPlayerBet("bob", 10);

    mockMvc.perform(post("/game/hit").param("playerName", "alice").session(bobSession))
        .andExpect(status().isConflict());

    mockMvc.perform(post("/game/hit").param("playerName", "alice").session(new MockHttpSession()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void joinedPlayerSessionCanHitStandAndFoldWithoutUnauthorized() throws Exception {
    MockHttpSession aliceSession = new MockHttpSession();

    mockMvc.perform(post("/room/join").param("name", "alice").with(csrf()).session(aliceSession))
        .andExpect(status().isOk())
        .andExpect(view().name("room.html"));

    mockMvc.perform(post("/room/join").param("name", "bob").with(csrf()))
        .andExpect(status().isOk())
        .andExpect(view().name("room.html"));

    betService.initializePlayerBets();
    betService.payPlayerBet("alice", 10);
    betService.payPlayerBet("bob", 10);

    mockMvc.perform(post("/game/stand").session(aliceSession))
        .andExpect(status().isOk());
  }

  @Test
  void joinedPlayerSessionCanFoldWithoutUnauthorized() throws Exception {
    MockHttpSession aliceSession = new MockHttpSession();

    mockMvc.perform(post("/room/join").param("name", "alice").with(csrf()).session(aliceSession))
        .andExpect(status().isOk())
        .andExpect(view().name("room.html"));

    mockMvc.perform(post("/room/join").param("name", "bob").with(csrf()))
        .andExpect(status().isOk())
        .andExpect(view().name("room.html"));

    betService.initializePlayerBets();
    betService.payPlayerBet("alice", 10);
    betService.payPlayerBet("bob", 10);

    mockMvc.perform(post("/game/fold").session(aliceSession))
        .andExpect(status().isOk());
  }

  // Issue #65 AC1: 全プレイヤーの行動完了前は精算しない
  @Test
  void settleBeforeAllActionsCompleteReturnsConflict() throws Exception {
    joinTwoPlayersWithPaidBets();
    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk());

    mockMvc.perform(post("/game/settle").session(sessionFor("alice")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("全プレイヤーの行動が終了していません。"));
  }

  // Issue #65 AC2/AC3/AC4: 全員完了後に精算し、状態へ反映、再精算を拒否する
  @Test
  void allActionsCompleteSettlesAndRepeatedSettlementIsRejected() throws Exception {
    joinTwoPlayersWithPaidBets();

    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

    mockMvc.perform(post("/game/stand").param("playerName", "bob").session(sessionFor("bob")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("FINISHED"))
        .andExpect(jsonPath("$.dealerHand.length()").isNumber())
        .andExpect(jsonPath("$.dealerScore").isNumber())
        .andExpect(jsonPath("$.playerStates[0].outcome").isNotEmpty())
        .andExpect(jsonPath("$.playerStates[0].payout").isNumber())
        .andExpect(jsonPath("$.playerStates[0].balance").isNumber())
        .andExpect(jsonPath("$.playerStates[1].outcome").isNotEmpty())
        .andExpect(jsonPath("$.playerStates[1].payout").isNumber())
        .andExpect(jsonPath("$.playerStates[1].balance").isNumber());

    mockMvc.perform(post("/game/settle").session(sessionFor("alice")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("進行中のゲームではありません。"));
  }

  // Issue #66 AC1: ゲーム開始時はラウンド1/7として状態に含まれる
  @Test
  void stateShowsRoundOneOfSeven() throws Exception {
    joinTwoPlayersWithPaidBets();

    mockMvc.perform(get("/game/state").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.roundNumber").value(1))
        .andExpect(jsonPath("$.maxRounds").value(7))
        .andExpect(jsonPath("$.finalRound").value(false));
  }

  // Issue #66 AC2/AC4: 精算後だけ次ラウンドへ進み、手札・掛け金・ラウンド番号を更新する
  @Test
  void nextRoundAfterSettlementStartsRoundTwoAndRepeatedStartIsRejected() throws Exception {
    joinTwoPlayersWithPaidBets();

    mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
        .andExpect(status().isOk());
    mockMvc.perform(post("/game/stand").param("playerName", "bob").session(sessionFor("bob")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("FINISHED"));

    mockMvc.perform(post("/game/next-round").session(sessionFor("alice")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.roundNumber").value(2))
        .andExpect(jsonPath("$.finalRound").value(false))
        .andExpect(jsonPath("$.bettingPhase").value(true))
        .andExpect(jsonPath("$.playerStates[0].hand.length()").value(2));

    mockMvc.perform(post("/game/next-round").session(sessionFor("alice")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("ラウンド精算が完了していません。"));
  }

  // Issue #66 AC3/AC4: 未精算時とラウンド7終了後は次ラウンドを開始しない
  @Test
  void nextRoundBeforeSettlementAndAfterRoundSevenIsRejected() throws Exception {
    joinTwoPlayersWithPaidBets();

    mockMvc.perform(post("/game/next-round").session(sessionFor("alice")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("ラウンド精算が完了していません。"));

    for (int round = 1; round <= 7; round++) {
      if (round > 1) {
        betService.payPlayerBet("alice", 10);
        betService.payPlayerBet("bob", 10);
      }

      mockMvc.perform(post("/game/stand").param("playerName", "alice").session(sessionFor("alice")))
          .andExpect(status().isOk());
      mockMvc.perform(post("/game/stand").param("playerName", "bob").session(sessionFor("bob")))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value("FINISHED"));

      if (round < 7) {
        mockMvc.perform(post("/game/next-round").session(sessionFor("alice")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.roundNumber").value(round + 1));
      }
    }

    mockMvc.perform(post("/game/next-round").session(sessionFor("alice")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("最終ラウンドのため次ラウンドは開始できません。"));
  }
}
