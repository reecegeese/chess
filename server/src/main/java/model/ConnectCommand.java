package model;

import chess.ChessGame;
import websocket.commands.UserGameCommand;

public class ConnectCommand extends UserGameCommand {
    private final String visitorName;
    private final ChessGame.TeamColor teamColor;

    public ConnectCommand(String visitorName, ChessGame.TeamColor teamColor
                            ,String authToken, Integer gameID) {
        super(CommandType.CONNECT, authToken, gameID);
        this.visitorName = visitorName;
        this.teamColor = teamColor;
    }

    public String getVisitorName() { return visitorName; }
    public ChessGame.TeamColor getTeamColor() { return teamColor; }
}