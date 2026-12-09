package model;

import chess.ChessGame;
import websocket.commands.UserGameCommand;

public class ResignCommand extends UserGameCommand {
    private final String visitorName;
    private final ChessGame.TeamColor teamColor;

    public ResignCommand(String visitorName, String authToken, Integer gameID, ChessGame.TeamColor teamColor) {
        super(CommandType.RESIGN, authToken, gameID);
        this.visitorName = visitorName;
        this.teamColor = teamColor;
    }

    public String getVisitorName() { return visitorName; }
    public ChessGame.TeamColor getTeamColor() { return teamColor; }
}