package oit.is.team2.team2project.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Service;

import oit.is.team2.team2project.model.BlackjackGame;
import oit.is.team2.team2project.model.BlackjackGame.Card;
import oit.is.team2.team2project.model.Player;

@Service
public class BlackjackService {

  @FunctionalInterface
  public interface CardSupplier {
    Card draw();
  }

  public synchronized BlackjackGame dealInitialCards(Collection<Player> players, CardSupplier cardSupplier) {
    BlackjackGame.validatePlayerCount(players.size());

    BlackjackGame game = new BlackjackGame(players);
    game.setStatus(BlackjackGame.GameStatus.IN_PROGRESS);

    for (int round = 0; round < 2; round++) {
      for (Player player : players) {
        game.addCardToPlayer(player.getName(), cardSupplier.draw());
      }
      game.addCardToDealer(cardSupplier.draw());
    }

    for (Player player : players) {
      List<Card> hand = game.getPlayerHand(player.getName());
      game.setPlayerScore(player.getName(), BlackjackGame.calculateScore(hand));
    }
    game.setDealerScore(BlackjackGame.calculateScore(game.getDealerHand()));

    return game;
  }

  public static CardSupplier shuffledDeckSupplier() {
    List<Card> deck = createDeck();
    java.util.Collections.shuffle(deck);
    ArrayList<Card> cards = new ArrayList<>(deck);
    int[] index = { 0 };

    return () -> {
      if (index[0] >= cards.size()) {
        throw new IllegalStateException("カードが不足しています。");
      }
      return cards.get(index[0]++);
    };
  }

  public static List<Card> createDeck() {
    List<String> suits = List.of("SPADE", "HEART", "DIAMOND", "CLUB");
    List<String> ranks = List.of("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K");
    ArrayList<Card> deck = new ArrayList<>();

    for (String suit : suits) {
      for (String rank : ranks) {
        deck.add(new Card(rank, suit));
      }
    }
    return deck;
  }
}
