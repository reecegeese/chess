package model;

import chess.ChessGame;
import websocket.commands.UserGameCommand;

public class MoveCommand extends UserGameCommand {
    private final ChessGame.TeamColor teamColor;
    private final String authToken;
    private final String[] params;
    private final Integer gameID;

    public MoveCommand(ChessGame.TeamColor teamColor, String authToken,
                       Integer gameID, String... params) {
        super(CommandType.MAKE_MOVE, authToken, gameID);
        this.teamColor = teamColor;
        this.authToken = authToken;
        this.gameID = gameID;
        this.params = params;
    }

    public ChessGame.TeamColor getTeamColor() { return teamColor; }
    public String getAuthToken() { return authToken; }
    public Integer getGameID() { return gameID; }
    public String[] getParams() { return params; }
}