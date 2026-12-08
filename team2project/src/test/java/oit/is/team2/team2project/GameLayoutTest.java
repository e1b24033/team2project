package oit.is.team2.team2project;

import static org.hamcrest.Matchers.containsString;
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
}
