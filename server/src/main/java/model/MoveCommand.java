package model;

import chess.ChessGame;
import websocket.commands.UserGameCommand;

public class MoveCommand extends UserGameCommand {
    private final ChessGame.TeamColor teamColor;
    private final String[] params;

    public MoveCommand(ChessGame.TeamColor teamColor, String authToken,
                       Integer gameID, String... params) {
        super(CommandType.MAKE_MOVE, authToken, gameID);
        this.teamColor = teamColor;
        this.params = params;
    }

    public ChessGame.TeamColor getTeamColor() { return teamColor; }
    public String[] getParams() { return params; }
}