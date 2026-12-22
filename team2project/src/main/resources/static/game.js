const actionEndpoints = {
  HIT: "/game/hit",
  STAND: "/game/stand",
  FOLD: "/game/fold"
};

const cardRankNumbers = {
  A: 1,
  2: 2,
  3: 3,
  4: 4,
  5: 5,
  6: 6,
  7: 7,
  8: 8,
  9: 9,
  10: 10,
  J: 11,
  Q: 12,
  K: 13
};
const cardSuitNames = {
  SPADE: "spade",
  HEART: "heart",
  DIAMOND: "diamond",
  CLUB: "club"
};

let sending = false;

function cardImageUrl(card) {
  const rankNumber = String(cardRankNumbers[card.rank]).padStart(2, "0");
  const suitName = cardSuitNames[card.suit];
  return `images/card_${suitName}_${rankNumber}.png`;
}

function renderCard(container, card) {
  const image = document.createElement("img");
  image.className = "card-image";
  image.src = cardImageUrl(card);
  image.alt = `${card.suit} ${card.rank}`;
  container.appendChild(image);
}

const stateEndpoint = "/game/state";

function setActionButtonsDisabled(disabled) {
  document.querySelectorAll("[data-action]").forEach((button) => {
    button.disabled = disabled;
  });
}

function setBetControlsDisabled(disabled) {
  const betAmount = document.querySelector("#bet-amount");
  const betButton = document.querySelector("#bet-button");
  if (betAmount) {
    betAmount.disabled = disabled;
  }
  if (betButton) {
    betButton.disabled = disabled;
  }
}

// サーバーの状態で、まだ操作できるプレイヤーがいるときだけボタンを有効にする。
function canAct(state) {
  return state.status === "IN_PROGRESS"
    && !state.bettingPhase
    && Array.isArray(state.playerStates)
    && state.playerStates.some((player) => player.actionAllowed);
}

function showError(message) {
  const error = document.querySelector("#action-error");
  if (error) {
    error.textContent = message;
  } else if (message) {
    console.error(message);
  }
}

async function readErrorMessage(response) {
  try {
    const body = await response.json();
    if (body && body.message) {
      return body.message;
    }
  } catch (ignored) {
    // JSONでない応答のときは番号だけを表示する
  }
  return `操作を送信できませんでした: ${response.status}`;
}

// 最新の状態を取り直して表示し、ボタンの有効/無効を決める。
// 状態を取れなかったときは、操作できるか分からないのでボタンを無効のままにする。
async function loadGameState() {
  try {
    const response = await fetch(stateEndpoint);
    if (!response.ok) {
      throw new Error(await readErrorMessage(response));
    }
    const state = await response.json();
    renderGameState(state);
    renderBetState(state);
    setActionButtonsDisabled(!canAct(state));
    renderNextRoundState(state);
    return true;
  } catch (exception) {
    setActionButtonsDisabled(true);
    setBetControlsDisabled(true);
    showError(`${exception.message}(画面を再読み込みしてください)`);
    return false;
  }
}

function renderText(field, value) {
  const element = document.querySelector(`[data-field="${field}"]`);
  if (element) {
    element.textContent = value ?? "-";
  }
}

function renderGameState(state) {
  if (!state) {
    return;
  }

  renderText("status", state.status);
  renderText("dealerScore", state.dealerScore);
  renderText("roundNumber", state.roundNumber);
  renderText("maxRounds", state.maxRounds);

  const dealerHand = document.querySelector("#dealer-hand");
  if (dealerHand && Array.isArray(state.dealerHand)) {
    dealerHand.replaceChildren();
    state.dealerHand.forEach((card) => renderCard(dealerHand, card));
  }

  if (Array.isArray(state.playerStates)) {
    // 参加者がいない枠は空にして、前の表示や見本のカードを残さない。
    document.querySelectorAll(".player-slot").forEach((slot, index) => {
      const player = state.playerStates[index] ?? {};

      slot.querySelector('[data-field="playerName"]').textContent = player.playerName ?? "-";
      // 持ち金はサーバーが返す保存済みの値をそのまま表示し、画面側では計算しない。
      slot.querySelector('[data-field="balance"]').textContent = player.balance ?? "-";
      slot.querySelector('[data-field="score"]').textContent = player.score ?? "-";
      slot.querySelector('[data-field="action"]').textContent = player.action ?? "-";
      slot.querySelector('[data-field="outcome"]').textContent = player.outcome ?? "-";
      slot.querySelector('[data-field="payout"]').textContent = player.payout ?? "-";

      const hand = slot.querySelector('[data-field="hand"]');
      if (hand) {
        hand.replaceChildren();
        (player.hand ?? []).forEach((card) => renderCard(hand, card));
      }
    });
  }
}

function renderBetState(state) {
  const betArea = document.querySelector("#bet-area");
  const betAmount = document.querySelector("#bet-amount");
  const betButton = document.querySelector("#bet-button");
  const betStatus = document.querySelector("#bet-status");
  if (!betArea || !betAmount || !betButton || !betStatus) {
    return;
  }

  if (!state.bettingPhase) {
    betArea.hidden = true;
    betStatus.textContent = "";
    return;
  }

  betArea.hidden = false;
  const currentPlayer = (state.playerStates ?? []).find((player) =>
    player.playerName === state.currentBetPlayerName);
  const maximum = currentPlayer?.balance ?? 1;
  const canPayBet = (state.playerStates ?? []).some((player) => player.betActionAllowed);
  betAmount.min = "1";
  betAmount.max = String(maximum);
  betAmount.step = "1";
  setBetControlsDisabled(!canPayBet);
  betStatus.textContent = canPayBet
    ? `${state.currentBetPlayerName ?? "プレイヤー"}の掛け金を支払う（持ち金上限: ${maximum}）`
    : `${state.currentBetPlayerName ?? "プレイヤー"}の掛け金支払いを待っています。`;
}

function renderNextRoundState(state) {
  const button = document.querySelector("#next-round-button");
  if (!button) {
    return;
  }

  button.hidden = !(state.status === "FINISHED" && !state.finalRound);
}

async function sendAction(action) {
  if (sending) {
    return;
  }

  const endpoint = actionEndpoints[action];
  if (!endpoint) {
    return;
  }

  sending = true;
  setActionButtonsDisabled(true);
  showError("");

  try {
    const response = await fetch(endpoint, { method: "POST" });

    if (!response.ok) {
      throw new Error(await readErrorMessage(response));
    }

    const state = await response.json();
    renderGameState(state);
    renderBetState(state);
    setActionButtonsDisabled(!canAct(state));
    renderNextRoundState(state);
  } catch (exception) {
    showError(exception.message);
    // エラー時はボタンをそのまま戻さず、サーバーの状態を確かめてから決める。
    const loaded = await loadGameState();
    if (loaded) {
      showError(exception.message);
    }
  } finally {
    sending = false;
  }
}

async function sendBet() {
  const betAmount = document.querySelector("#bet-amount");
  const betButton = document.querySelector("#bet-button");
  if (!betAmount || !betButton) {
    return;
  }

  const amount = Number(betAmount.value);
  if (!Number.isInteger(amount) || amount < 1) {
    showError("掛け金は1チップ以上の整数で入力してください。");
    return;
  }

  betButton.disabled = true;
  showError("");
  try {
    const response = await fetch(`/game/bet?amount=${amount}`, {
      method: "POST"
    });
    if (!response.ok) {
      throw new Error(await readErrorMessage(response));
    }

    const nextState = await response.json();
    renderGameState(nextState);
    renderBetState(nextState);
    renderNextRoundState(nextState);
    setActionButtonsDisabled(!canAct(nextState));
  } catch (exception) {
    showError(exception.message);
    await loadGameState();
  }
}

async function sendNextRound() {
  const button = document.querySelector("#next-round-button");
  if (button) {
    button.disabled = true;
  }
  showError("");

  try {
    const response = await fetch("/game/next-round", { method: "POST" });
    if (!response.ok) {
      throw new Error(await readErrorMessage(response));
    }

    const state = await response.json();
    renderGameState(state);
    renderBetState(state);
    renderNextRoundState(state);
    setActionButtonsDisabled(!canAct(state));
  } catch (exception) {
    showError(exception.message);
    await loadGameState();
  } finally {
    if (button) {
      button.disabled = false;
    }
  }
}

document.querySelectorAll("[data-action]").forEach((button) => {
  button.addEventListener("click", () => sendAction(button.dataset.action));
});

const helpToggle = document.querySelector("#help-toggle");
const helpContent = document.querySelector("#help-content");

if (helpToggle && helpContent) {
  helpToggle.addEventListener("click", () => {
    const isOpen = helpToggle.getAttribute("aria-expanded") === "true";
    helpToggle.setAttribute("aria-expanded", String(!isOpen));
    helpToggle.textContent = isOpen ? "遊び方を表示" : "遊び方を閉じる";
    helpContent.hidden = isOpen;
  });
}

setBetControlsDisabled(true);
loadGameState();
setInterval(loadGameState, 10000);

const betButton = document.querySelector("#bet-button");
if (betButton) {
  betButton.addEventListener("click", sendBet);
}

const nextRoundButton = document.querySelector("#next-round-button");
if (nextRoundButton) {
  nextRoundButton.addEventListener("click", sendNextRound);
}
