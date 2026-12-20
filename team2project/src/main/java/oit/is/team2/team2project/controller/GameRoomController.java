package oit.is.team2.team2project.controller;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.ModelMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import oit.is.team2.team2project.model.Player;
import oit.is.team2.team2project.service.GameRoomService;

@Controller
public class GameRoomController {
  private final GameRoomService gameRoomService;

  public GameRoomController(GameRoomService gameRoomService) {
    this.gameRoomService = gameRoomService;
  }

  @GetMapping("/")
  public String index() {
    return "index.html";
  }

  @PostMapping("/room/join")
  public String join(@RequestParam(defaultValue = "") String name, ModelMap model, HttpSession session) {
    String playerName = name.strip();
    if (playerName.isEmpty()) {
      model.addAttribute("errorMessage", "名前を入力してください。");
      return "index.html";
    }

    try {
      String sessionPlayerName = (String) session.getAttribute("playerName");
      if (sessionPlayerName != null) {
        model.addAttribute("errorMessage", "このブラウザーはすでに参加しています: " + sessionPlayerName);
        return "index.html";
      }

      Player player = gameRoomService.join(playerName);
      session.setAttribute("name", playerName);
      session.setAttribute("playerName", playerName);
      model.addAttribute("player", player);
      model.addAttribute("players", gameRoomService.getPlayers());
      model.addAttribute("started", gameRoomService.isStarted());
      if (gameRoomService.isStarted()) {
        return "redirect:/game.html";
      }
      return "room.html";
    } catch (IllegalStateException e) {
      if (e.getMessage().equals("このプレイヤー名はすでに参加しています。")) {
        session.setAttribute("name", playerName);
      }
      model.addAttribute("errorMessage", e.getMessage());
      return "index.html";
    }
  }

  @PostMapping("/room/start")
  public String start(ModelMap model) {
    GameRoomService.StartResult result = gameRoomService.startGame();
    if (result.success()) {
      return "redirect:/game.html";
    }
    model.addAttribute("errorMessage", result.message());
    model.addAttribute("players", gameRoomService.getPlayers());
    model.addAttribute("started", gameRoomService.isStarted());
    return "room.html";
  }

  @GetMapping("/room")
  public String room(ModelMap model) {
    if (gameRoomService.isStarted()) {
      return "redirect:/game.html";
    }
    model.addAttribute("players", gameRoomService.getPlayers());
    model.addAttribute("started", gameRoomService.isStarted());
    model.addAttribute("autoRefresh", true);
    return "room.html";
  }
}
