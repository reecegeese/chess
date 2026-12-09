package model;

import chess.ChessGame;
import chess.ChessMove;
import websocket.commands.UserGameCommand;

public class MoveCommand extends UserGameCommand {
    private final ChessGame.TeamColor teamColor;
    private final ChessMove move;

    public MoveCommand(ChessGame.TeamColor teamColor, String authToken,
                       Integer game, ChessMove move) {
        super(CommandType.MAKE_MOVE, authToken, game);
        this.teamColor = teamColor;
        this.move = move;
    }

    public ChessGame.TeamColor getTeamColor() { return teamColor; }
    public ChessMove getMove() { return move; }
}