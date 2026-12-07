package oit.is.team2.team2project.model;

// 賭け金は整数のチップ単位で扱う
public class Bet {
  String playerName;
  int amount;
  boolean paid;
  boolean returned;
  boolean settled;

  // 賭け情報は支払い前に生成するため、生成時点では未払い・未返却とする
  public Bet(String playerName, int amount) {
    this.playerName = playerName;
    this.amount = amount;
    this.paid = false;
    this.returned = false;
  }

  // 支払い済みかつ返却済みのときに精算済みとみなす
  public boolean isSettled() {
    return settled || (paid && returned);
  }

  public void setSettled(boolean settled) {
    this.settled = settled;
  }

  public String getPlayerName() {
    return playerName;
  }

  public void setPlayerName(String playerName) {
    this.playerName = playerName;
  }

  public int getAmount() {
    return amount;
  }

  public void setAmount(int amount) {
    this.amount = amount;
  }

  public boolean isPaid() {
    return paid;
  }

  public void setPaid(boolean paid) {
    this.paid = paid;
  }

  public boolean isReturned() {
    return returned;
  }

  public void setReturned(boolean returned) {
    this.returned = returned;
  }
}
