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

function setActionButtonsDisabled(disabled) {
  document.querySelectorAll("[data-action]").forEach((button) => {
    button.disabled = disabled;
  });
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

  const dealerHand = document.querySelector("#dealer-hand");
  if (dealerHand && Array.isArray(state.dealerHand)) {
    dealerHand.replaceChildren();
    state.dealerHand.forEach((card) => renderCard(dealerHand, card));
  }

  if (Array.isArray(state.playerStates)) {
    state.playerStates.forEach((player, index) => {
      const slot = document.querySelector(`#player-${index + 1}`);
      if (!slot) {
        return;
      }

      slot.querySelector('[data-field="playerName"]').textContent = player.playerName ?? "-";
      slot.querySelector('[data-field="score"]').textContent = player.score ?? "-";
      slot.querySelector('[data-field="action"]').textContent = player.action ?? "-";
      slot.querySelector('[data-field="outcome"]').textContent = player.outcome ?? "-";
      slot.querySelector('[data-field="payout"]').textContent = player.payout ?? "-";

      const hand = slot.querySelector('[data-field="hand"]');
      if (hand && Array.isArray(player.hand)) {
        hand.replaceChildren();
        player.hand.forEach((card) => renderCard(hand, card));
      }
    });
  }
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

  const error = document.querySelector("#action-error");
  if (error) {
    error.textContent = "";
  }

  try {
    const response = await fetch(endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ action })
    });

    if (!response.ok) {
      throw new Error(`操作を送信できませんでした: ${response.status}`);
    }

    const state = await response.json();
    renderGameState(state);
  } catch (exception) {
    if (error) {
      error.textContent = exception.message;
    } else {
      console.error(exception);
    }
  } finally {
    sending = false;
    setActionButtonsDisabled(false);
  }
}

document.querySelectorAll("[data-action]").forEach((button) => {
  button.addEventListener("click", () => sendAction(button.dataset.action));
});
