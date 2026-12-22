package oit.is.team2.team2project;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import oit.is.team2.team2project.model.BlackjackGame;

@SpringBootTest
@AutoConfigureMockMvc
class GameLayoutTest {

  @Autowired
  MockMvc mockMvc;

  // AC1: カード、手札、得点、全員の状態の表示領域がある
  @Test
  void gamePageHasAreasForCardsHandsScoresAndStates() throws Exception {
    mockMvc.perform(get("/game.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("id=\"game-status\"")))
        .andExpect(content().string(containsString("id=\"dealer-hand\"")))
        .andExpect(content().string(containsString("id=\"dealer-score\"")))
        .andExpect(content().string(containsString("id=\"players-area\"")))
        .andExpect(content().string(containsString("data-field=\"hand\"")))
        .andExpect(content().string(containsString("data-field=\"score\"")))
        .andExpect(content().string(containsString("data-field=\"action\"")))
        .andExpect(content().string(containsString("id=\"action-area\"")))
        .andExpect(content().string(containsString("id=\"help-panel\"")));
  }

  // AC2: 複数の参加者を区別できる（最大人数分の枠にそれぞれ異なるラベルとクラスがある）
  @Test
  void gamePageDistinguishesEachPlayer() throws Exception {
    for (int i = 1; i <= BlackjackGame.MAX_PLAYERS; i++) {
      mockMvc.perform(get("/game.html"))
          .andExpect(status().isOk())
          .andExpect(content().string(containsString("id=\"player-" + i + "\"")))
          .andExpect(content().string(containsString("player-slot--" + i)))
          .andExpect(content().string(containsString(">P" + i + "<")));
    }
  }

  // AC1/AC2: 個別カード画像と操作画像、代替テキストがある
  @Test
  void gamePageHasCardAndActionImagesWithFallbackLabels() throws Exception {
    mockMvc.perform(get("/game.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("images/card_spade_01.png")))
        .andExpect(content().string(containsString("images/card_heart_13.png")))
        .andExpect(content().string(containsString("hit-image")))
        .andExpect(content().string(containsString("stand-image")))
        .andExpect(content().string(containsString("fold-image")))
        .andExpect(content().string(containsString("aria-label=\"Hit\"")))
        .andExpect(content().string(containsString("aria-label=\"Stand\"")))
        .andExpect(content().string(containsString("aria-label=\"Fold\"")));

    mockMvc.perform(get("/game.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("cardRankNumbers")))
        .andExpect(content().string(containsString("cardSuitNames")));
  }

  // AC1/AC2/AC3: 操作スクリプト、各操作、送信中のボタン無効化がある
  @Test
  void gamePageLoadsActionScriptAndDefinesAllOperations() throws Exception {
    mockMvc.perform(get("/game.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("<script src=\"game.js\"></script>")))
        .andExpect(content().string(containsString("id=\"action-error\"")));

    mockMvc.perform(get("/game.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("HIT: \"/game/hit\"")))
        .andExpect(content().string(containsString("STAND: \"/game/stand\"")))
        .andExpect(content().string(containsString("FOLD: \"/game/fold\"")))
        .andExpect(content().string(containsString("let sending = false")))
        .andExpect(content().string(containsString("button.disabled = disabled")))
        .andExpect(content().string(containsString("renderGameState(state)")));
  }

  // AC1/リスク対策: 画面を開いたら状態を取得し、エラー時は状態を取り直してからボタンを決める
  @Test
  void gameScriptLoadsStateAndDoesNotBlindlyReenableButtonsOnError() throws Exception {
    mockMvc.perform(get("/game.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("const stateEndpoint = \"/game/state\"")))
        .andExpect(content().string(containsString("setActionButtonsDisabled(!canAct(state))")))
        .andExpect(content().string(containsString("const loaded = await loadGameState()")))
        .andExpect(content().string(containsString("player.actionAllowed")));
  }

  // AC: 10秒ごとにゲーム状態を取得し、説明パネルを開閉できる
  @Test
  void gamePagePollsStateAndHasToggleableHelpPanel() throws Exception {
    mockMvc.perform(get("/game.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("id=\"help-toggle\"")))
        .andExpect(content().string(containsString("aria-expanded=\"false\"")))
        .andExpect(content().string(containsString("id=\"help-content\"")))
        .andExpect(content().string(containsString("game.css")));

    mockMvc.perform(get("/game.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("setInterval(loadGameState, 10000)")))
        .andExpect(content().string(containsString("helpToggle.addEventListener")))
        .andExpect(content().string(containsString("aria-expanded")))
        .andExpect(content().string(containsString("hidden")));
  }

  // Issue #59 AC2/AC3: 各プレイヤー枠に持ち金欄があり、状態取得のたびにサーバーの値を表示する
  @Test
  void gamePageShowsBalanceForEachPlayer() throws Exception {
    String html = mockMvc.perform(get("/game.html"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    int balanceFields = html.split("data-field=\"balance\"", -1).length - 1;
    assertEquals(BlackjackGame.MAX_PLAYERS, balanceFields);

    mockMvc.perform(get("/game.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(
            "slot.querySelector('[data-field=\"balance\"]').textContent = player.balance ?? \"-\"")))
        .andExpect(content().string(containsString("setInterval(loadGameState, 10000)")));
  }

  // Issue #62: 掛け金入力と支払いフェーズ、未払い時のカード操作ゲートがある
  @Test
  void gamePageHasBetInputAndPaymentPhaseGate() throws Exception {
    mockMvc.perform(get("/game.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("id=\"bet-area\"")))
        .andExpect(content().string(containsString("id=\"bet-amount\"")))
        .andExpect(content().string(containsString("id=\"bet-button\"")))
        .andExpect(content().string(containsString("id=\"next-round-button\"")))
        .andExpect(content().string(containsString("id=\"bet-button\" class=\"text-action-button\"")))
        .andExpect(content().string(containsString("id=\"next-round-button\" class=\"text-action-button\"")));

    mockMvc.perform(get("/game.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("renderBetState(state)")))
        .andExpect(content().string(containsString("/game/bet")))
        .andExpect(content().string(containsString("state.bettingPhase")))
        .andExpect(content().string(containsString("!state.bettingPhase")));
  }

  // Issue #66 AC1: ラウンド番号と最大ラウンドの表示領域がある
  @Test
  void gamePageHasRoundNumberDisplayAndScriptFields() throws Exception {
    mockMvc.perform(get("/game.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("data-field=\"roundNumber\"")))
        .andExpect(content().string(containsString("data-field=\"maxRounds\"")))
        .andExpect(content().string(containsString("id=\"next-round-button\" class=\"text-action-button\"")))
        .andExpect(content().string(containsString("id=\"bet-button\" class=\"text-action-button\"")));

    mockMvc.perform(get("/game.js"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("state.roundNumber")))
        .andExpect(content().string(containsString("state.maxRounds")))
        .andExpect(content().string(containsString("/game/next-round")));
  }
}
