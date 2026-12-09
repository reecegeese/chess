package client;

import java.util.*;

import chess.*;
import client.exceptions.*;
import client.model.*;
import client.websocket.*;
import com.google.gson.Gson;
import websocket.messages.ServerMessage;

import static chess.ChessGame.TeamColor.*;
import static chess.ChessPiece.PieceType.*;
import static ui.EscapeSequences.*;
import static websocket.messages.ServerMessage.ServerMessageType.*;

public class ChessClient implements NotificationObserver{
    private final ServerFacade sf;
    private final WebSocketFacade ws;
    private RegisterResult currentUserData;
    private ChessGame.TeamColor currentTeamColor;
    private ChessGame currentGame;
    private State state = State.LOGGEDOUT;
    int index = 1;
    boolean gameOver;
    Map<Integer, Integer> indexIdMap = new HashMap<>();
    boolean playing = false;
    private final Gson gson = new Gson();

    public sealed interface EvalResult {
        record EvalString(String text) implements EvalResult {}
        record EvalList(ListGamesResult list) implements EvalResult {}
    }

    public ChessClient(String serverUrl) throws ResponseException {
        sf = new ServerFacade(serverUrl);
        ws = new WebSocketFacade(serverUrl, this);
        currentUserData = new RegisterResult(null, null);
    }

    public void run() {
        System.out.println("♕ Welcome to 240 Chess. Type Help to get started ♕");
        System.out.print(help());
        Scanner scanner = new Scanner(System.in);
        EvalResult result = new EvalResult.EvalString("");
        while (!result.equals(new EvalResult.EvalString("quit"))) {
            playing = false;
            currentTeamColor = null;
            printPrompt();
            String line = scanner.nextLine();
            result = eval(line);
            try {
                switch (result) {
                    case EvalResult.EvalString s -> System.out.println(s.text());
                    case EvalResult.EvalList l    -> clientListGames(l);
                }
            } catch (Throwable e){
                var msg = e.toString();
                System.out.print(msg);
            }
        }
    }

    public void runGame(int gameID, ChessGame.TeamColor teamColor) {
        System.out.print(gameHelp());
        Scanner scanner = new Scanner(System.in);
        EvalResult result = new EvalResult.EvalString("");
        while (!result.equals(new EvalResult.EvalString("leave"))) {
            printPrompt();
            String line = scanner.nextLine();
            result = gameEval(gameID, line, teamColor);
            try {
                switch (result) {
                    case EvalResult.EvalString s -> System.out.println(s.text());
                    case EvalResult.EvalList l    -> clientListGames(l);
                }
            } catch (Throwable e){
                var msg = e.toString();
                System.out.print(msg);
            }
        }
    }

    public void runConfirmResign(int gameID) throws Exception {
        System.out.print(confirmResignHelp());
        Scanner scanner = new Scanner(System.in);
        String result = "";
        while (!result.equals("no") && !result.equals("yes")) {
            printPrompt();
            String line = scanner.nextLine();
            result = confirmResignEval(line, gameID);
            System.out.println(result);
        }
    }

    public void clientListGames(EvalResult.EvalList l) {
        indexIdMap.clear();
        index = 1;
        for (var game : l.list().games()) {
            String whiteUser = game.whiteUsername() == null ? "empty" : game.whiteUsername();
            String blackUser = game.blackUsername() == null ? "empty" : game.blackUsername();
            indexIdMap.put(index, game.gameID());
            System.out.println("Game #" + index + " - Name: " + game.gameName() + " - White Player: " + whiteUser
                    + " - Black Player: " + blackUser);
            index += 1;
        }
    }

    public EvalResult eval(String input) {
        try {
            String[] tokens = input.toLowerCase().split(" ");
            String cmd = (tokens.length > 0) ? tokens[0] : "help";
            String[] params = Arrays.copyOfRange(tokens, 1, tokens.length);
            return switch (cmd) {
                case "register" -> new EvalResult.EvalString(register(params));
                case "login" -> new EvalResult.EvalString(logIn(params));
                case "logout" -> new EvalResult.EvalString(logOut(currentUserData));
                case "create" -> new EvalResult.EvalString(createGame(params));
                case "list" -> new EvalResult.EvalList(listGames());
                case "join" -> new EvalResult.EvalString(joinGame(params));
                case "observe" -> new EvalResult.EvalString(observeGame(params));
                case "quit" -> new EvalResult.EvalString("quit");
                default -> new EvalResult.EvalString(help());
            };
        } catch (Exception ex) {
            return new EvalResult.EvalString(ex.getMessage());
        }
    }

    public EvalResult gameEval(int gameID, String input, ChessGame.TeamColor teamColor) {
        try {
            EvalResult result = new EvalResult.EvalString("");
            String[] tokens = input.toLowerCase().split(" ");
            String cmd = (tokens.length > 0) ? tokens[0] : "help";
            String[] params = Arrays.copyOfRange(tokens, 1, tokens.length);
            switch (cmd) {
                case "move" -> result = new EvalResult.EvalString(makeMove(gameID, teamColor, currentGame, params));
                case "legal" -> highlightLegal(currentGame, teamColor, params);
                case "redraw" -> printBoard(currentGame.getBoard(), teamColor);
                case "resign" -> {
                    runConfirmResign(gameID);
                    result = new EvalResult.EvalString("");
                }
                case "leave" -> {
                    gameOver = false;
                    result = new EvalResult.EvalString(leaveGame(gameID));
                }
                default -> result = new EvalResult.EvalString(gameHelp());
            }
            return result;
        } catch (Exception ex) {
            return new EvalResult.EvalString(ex.getMessage());
        }
    }

    public String confirmResignEval(String input, int gameID) throws Exception {
        String[] tokens = input.toLowerCase().split(" ");
        String cmd = (tokens.length > 0) ? tokens[0] : "help";
        String result;
        switch (cmd) {
            case "yes" -> {
                resign(gameID);
                result = "yes";
            }
            case "no" -> result = "no";
            default -> result = confirmResignHelp();
        }
        return result;
    }

    public String register(String... params) throws Exception {
        if (params.length == 3) {
            RegisterRequest request = new RegisterRequest(params[0], params[1], params[2]);
            RegisterResult result = sf.register(request);
            currentUserData = result;
            state = State.LOGGEDIN;
            return String.format("You have registered as %s.", result.username());
        }
        throw new ResponseException(ResponseException.Code.ClientError, "Expected: register <USERNAME>, <PASSWORD>, <EMAIL>");
    }

    public String logIn(String... params) throws Exception {
        if (state == State.LOGGEDIN) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are already logged in");
        }
        if (params.length == 2) {
            LogInRequest request = new LogInRequest(params[0], params[1]);
            RegisterResult result = sf.logIn(request);
            currentUserData = result;
            state = State.LOGGEDIN;
            return String.format("You have logged in as %s.", result.username());
        }
        throw new ResponseException(ResponseException.Code.ClientError, "Expected: logIn <USERNAME>, <PASSWORD>");
    }

    public String logOut(RegisterResult currentUserData) throws Exception {
        try {
            assertSignedIn();
            sf.logOut(currentUserData);
            state = State.LOGGEDOUT;
            return "You have logged out";
        } catch (Exception ex) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are not logged in");
        }
    }

    public String createGame(String... params) throws Exception {
        assertSignedIn();
        if (params.length == 1) {
            CreateGameRequest request = new CreateGameRequest(params[0], currentUserData.authToken());
            CreateResult result = sf.createGame(request);
            printBoard(result.board(), WHITE);
            return String.format("You have created the game %s.", params[0]);
        }
        throw new ResponseException(ResponseException.Code.ClientError, "Expected: create <GAME NAME>");
    }

    public ListGamesResult listGames() throws Exception {
        try {
            assertSignedIn();
            return sf.listGames(currentUserData.authToken());
        } catch (ResponseException ex) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are not logged in");
        }
    }

    public String joinGame(String... params) throws Exception {
        try {
            assertSignedIn();
            gameOver = false;
            if (params.length == 2) {
                playing = true;
                int gameIndex = Integer.parseInt(params[0]);
                if (!indexIdMap.containsKey(gameIndex)) {
                    return ("Game number " + gameIndex + " does not exist");
                }
                int gameID = indexIdMap.get(gameIndex);
                JoinGameRequest request = new JoinGameRequest(gameID, params[1], currentUserData.username(), currentUserData.authToken());
                sf.joinGame(request);
                if (params[1].toUpperCase().strip().equals("WHITE")) {
                    currentTeamColor = WHITE;
                } else {
                    currentTeamColor = BLACK;
                }
                ChessGame.TeamColor.valueOf(request.playerColor().toUpperCase());
                ws.enter(currentUserData.username(), currentTeamColor, currentUserData.authToken(), gameID);
                System.out.println("You joined game " + gameIndex + " as " + currentTeamColor);
                runGame(gameID, currentTeamColor);
                return String.format("You have left game %s", params[0]);
            }
        } catch (NumberFormatException ex) {
            return "Input " + params[0] + " is invalid, please input a number";
        } catch (ResponseException ex) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are not logged in");
        }
        throw new ResponseException(ResponseException.Code.ClientError, "Expected: join <GAME#> [WHITE | BLACK]");
    }

    public String observeGame(String... params) throws Exception {
        try {
            assertSignedIn();
            if (params.length == 1) {
                int gameIndex = Integer.parseInt(params[0]);
                int gameID = indexIdMap.get(gameIndex);
                JoinGameRequest request = new JoinGameRequest(gameID, "watch", currentUserData.username(), currentUserData.authToken());
                sf.joinGame(request);
                ChessGame.TeamColor.valueOf(request.playerColor().toUpperCase());
                ws.enter(currentUserData.username(), WATCH, currentUserData.authToken(), gameID);
                System.out.println("You are watching game " + gameIndex);
                currentTeamColor = WHITE;
                runGame(gameID, WHITE);
                return String.format("You stopped observing game %s", params[0]);
            }
        } catch (ResponseException ex) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are not logged in");
        }
        throw new ResponseException(ResponseException.Code.ClientError, "Expected: observe <GAME#>");
    }

    public String makeMove(int gameID, ChessGame.TeamColor teamColor, ChessGame game, String... params) throws Exception {
        try {
            assertSignedIn();
            assertPlaying();
            assertNotGameOver();
            ChessMove move;
            assertYourTurn(teamColor, currentGame);
            if (params[0].length() != 1 || !params[0].matches("[a-zA-Z]")
                    || params[1].length() != 1 || !params[1].matches("\\d+")
                    || params[2].length() != 1 || !params[2].matches("[a-zA-Z]")
                    || params[3].length() != 1 || !params[3].matches("\\d+")) {
                return "Expected: move <START_COLUMN_LETTER>, <START_ROW_NUMBER>, <END_COLUMN_LETTER>, <END_ROW_NUMBER>, <PROMOTION_PIECE>";
            }
            if (params.length == 4 || params.length == 5) {
                int startRow = letterToNumber(params[0]);
                int endRow = letterToNumber(params[2]);
                ChessPosition startPos = new ChessPosition(Integer.parseInt(params[1]), startRow);
                ChessPosition endPos = new ChessPosition(Integer.parseInt(params[3]), endRow);
                Collection<ChessMove> legalMoves = game.validMoves(startPos);
                if (params.length >= 5) {
                    move = new ChessMove(startPos, endPos, promotePiece(params[4]));
                } else {
                    move = new ChessMove(startPos, endPos, null);
                }
                if (!legalMoves.contains(move)) {
                    return "That is not a legal move";
                }
                ws.makeMove(teamColor, gameID, currentUserData.authToken(), move);
                return String.format("You made the move (%s, %s) to (%s, %s)", params[0], params[1], params[2], params[3]);
            }
        } catch (ResponseException ex) {
            throw new ResponseException(ResponseException.Code.ClientError, "You cannot make a move");
        }
        catch (UnauthorizedException ex) {
            throw new UnauthorizedException("It is not your turn");
        } catch (InvalidMoveException ex) {
            throw new InvalidMoveException("Invalid move");
        }
        String message = "Expected: move <START_COLUMN_LETTER>, <START_ROW_NUMBER>, <END_COLUMN_LETTER>, <END_ROW_NUMBER>, <PROMOTION_PIECE>";
        throw new ResponseException(ResponseException.Code.ClientError, message);
    }

    public String leaveGame(int gameID) throws Exception {
        try {
            assertSignedIn();
            ws.exit(currentUserData.username(), gameID, currentUserData.authToken());
            return "leave";
        } catch (ResponseException ex) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are not logged in");
        }
    }

    public void resign(int gameID) throws Exception {
        try {
            assertSignedIn();
            gameOver = true;
            ws.resign(currentUserData.username(), gameID, currentUserData.authToken(), currentTeamColor);
        } catch (ResponseException ex) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are not logged in");
        }
    }

    public String help() {
        if (state == State.LOGGEDOUT) {
            return """
                    - register <USERNAME>, <PASSWORD>, <EMAIL>
                    - login <USERNAME>, <PASSWORD>
                    - quit
                    - help
                    """;
        }
        return """
                - create <NAME>
                - list
                - join <GAME#> [WHITE | BLACK]
                - observe <GAME#>
                - logout
                - quit
                - help
                """;
    }

    public String gameHelp() {
        if (playing) {
            return """
                    - move <START_COLUMN_LETTER>, <START_ROW_NUMBER>, <END_COLUMN_LETTER>, <END_ROW_NUMBER>, <PROMOTION_PIECE>
                    - legal <START_COLUMN_LETTER>, <START_ROW_NUMBER>
                    - redraw
                    - leave
                    - resign
                    - help
                    """;
        }
        return """
                - redraw
                - legal <START_COLUMN_LETTER>, <START_ROW_NUMBER>
                - leave
                - help
                """;
    }

    public String confirmResignHelp() {
        return """
                Would you like to resign?
                - yes
                - no
                """;
    }

    private void assertSignedIn() throws Exception {
        if (state == State.LOGGEDOUT) {
            throw new ResponseException(ResponseException.Code.ClientError, "You must log in");
        }
    }
    private void assertPlaying() throws Exception {
        if (!playing) {
            throw new ResponseException(ResponseException.Code.ClientError, "You are not a player");
        }
    }
    private void assertYourTurn(ChessGame.TeamColor teamColor, ChessGame game) throws Exception {
        if (teamColor != game.getTeamTurn()) {
            throw new UnauthorizedException("It is not your turn");
        }
    }
    private void assertNotGameOver() throws Exception {
        if (gameOver) {
            throw new ResponseException(ResponseException.Code.ClientError, "This game has ended");
        }
    }
    private void printPrompt() {
        System.out.print("\n" + SET_TEXT_COLOR_BLACK + ">>> " + SET_TEXT_COLOR_WHITE);
    }

    private void highlightLegal(ChessGame game, ChessGame.TeamColor teamColor, String[] params) {
        boolean isWhite = teamColor == WHITE;
        ChessGame.TeamColor pieceColor = null;
        int startColumn = letterToNumber(params[0]);
        ChessPosition startPosition = new ChessPosition(Integer.parseInt(params[1]), startColumn);
        Collection<ChessMove> legalMoves = game.validMoves(startPosition);
        if (legalMoves == null || legalMoves.isEmpty()) {
            System.out.print("no legal moves found");
            return;
        }
        System.out.print("\n");
        String[] columns = {"a", "b", "c", "d", "e", "f", "g", "h"};
        printHeader(columns, isWhite);
        for (int i=0; i<8 ; i++) {
            int row = isWhite ? 8 - i : 1 + i ;
            System.out.print(SET_BG_COLOR_DARK_GREY + " " + row + " " + RESET_BG_COLOR);
            for (int j=0; j<8 ; j++) {
                int col = isWhite ? 1 + j : 8 - j;
                boolean lightSquare = (row + col) % 2 == 1;
                boolean highlight = legalMoves.contains(new ChessMove(startPosition, new ChessPosition(row, col), null));
                String bg = highlight ? SET_BG_COLOR_YELLOW : (lightSquare ? SET_BG_COLOR_WHITE : SET_BG_COLOR_BLACK);
                ChessPiece piece = game.getBoard().getPiece(new ChessPosition(row, col));
                if (piece != null) {
                    pieceColor = piece.getTeamColor();
                }
                if (pieceColor == WHITE) {
                    System.out.print(SET_TEXT_COLOR_RED + bg + pieceIcon(piece) + RESET_BG_COLOR + SET_TEXT_COLOR_WHITE);
                } else {
                    System.out.print(SET_TEXT_COLOR_BLUE + bg + pieceIcon(piece) + RESET_BG_COLOR + SET_TEXT_COLOR_WHITE);
                }
            }
            System.out.println(SET_BG_COLOR_DARK_GREY + " " + row + " " + RESET_BG_COLOR);
        }
        printHeader(columns, isWhite);
    }

    private void printBoard(ChessBoard board, ChessGame.TeamColor teamColor) {
        boolean isWhite = teamColor == WHITE;
        ChessGame.TeamColor pieceColor = null;
        System.out.print("\n");
        String[] columns = {"a", "b", "c", "d", "e", "f", "g", "h"};
        printHeader(columns, isWhite);
        for (int i=0; i<8 ; i++) {
            int row = isWhite ? 8 - i : 1 + i ;
            System.out.print(SET_BG_COLOR_DARK_GREY + " " + row + " " + RESET_BG_COLOR);
            for (int j=0; j<8 ; j++) {
                int col = isWhite ? 1 + j : 8 - j;
                boolean lightSquare = (row + col) % 2 == 1;
                String bg = lightSquare ? SET_BG_COLOR_WHITE : SET_BG_COLOR_BLACK;
                ChessPiece piece = board.getPiece(new ChessPosition(row, col));
                if (piece != null) {
                    pieceColor = piece.getTeamColor();
                }
                if (pieceColor == WHITE) {
                    System.out.print(SET_TEXT_COLOR_RED + bg + pieceIcon(piece) + RESET_BG_COLOR + SET_TEXT_COLOR_WHITE);
                } else {
                    System.out.print(SET_TEXT_COLOR_BLUE + bg + pieceIcon(piece) + RESET_BG_COLOR + SET_TEXT_COLOR_WHITE);
                }
            }
            System.out.println(SET_BG_COLOR_DARK_GREY + " " + row + " " + RESET_BG_COLOR);
        }
        printHeader(columns, isWhite);
    }

    private void printHeader(String[] columns, boolean isWhite) {
        System.out.print(SET_BG_COLOR_DARK_GREY + "   " + RESET_BG_COLOR);
        String letter;
        for (int n = 0; n < 8; n++) {
            if (isWhite) {
                letter = columns[n];
            } else {
                letter = columns[7 - n];
            }
            System.out.print(SET_BG_COLOR_DARK_GREY + " " + letter + " " + RESET_BG_COLOR);
            if (n==0 || n==2 || n==3 || n==5 || n==6) {
                System.out.print(SET_BG_COLOR_DARK_GREY + " " + RESET_BG_COLOR);
            }
        }
        System.out.print(SET_BG_COLOR_DARK_GREY + "   " + RESET_BG_COLOR + "\n");
    }

    private static String pieceIcon(ChessPiece piece) {
        if (piece == null) {
            return EMPTY;
        }
        return switch (piece.getTeamColor()) {
            case WHITE, WATCH-> switch (piece.getPieceType()) {
                case KING -> WHITE_KING;
                case QUEEN -> WHITE_QUEEN;
                case BISHOP -> WHITE_BISHOP;
                case KNIGHT -> WHITE_KNIGHT;
                case ROOK -> WHITE_ROOK;
                case PAWN -> WHITE_PAWN;
                };
            case BLACK -> switch (piece.getPieceType()) {
                case KING -> BLACK_KING;
                case QUEEN -> BLACK_QUEEN;
                case BISHOP -> BLACK_BISHOP;
                case KNIGHT -> BLACK_KNIGHT;
                case ROOK -> BLACK_ROOK;
                case PAWN -> BLACK_PAWN;
            };
        };
    }

    public int letterToNumber(String letter) {
        return switch (letter) {
            case "a" -> 1;
            case "b" -> 2;
            case "c" -> 3;
            case "d" -> 4;
            case "e" -> 5;
            case "f" -> 6;
            case "g" -> 7;
            default -> 8;
        };
    }

    public ChessPiece.PieceType promotePiece(String piece) {
        return switch (piece.toLowerCase()) {
            case "rook" -> ROOK;
            case "knight" -> KNIGHT;
            case "bishop" -> BISHOP;
            default -> QUEEN;
        };
    }

    @Override
    public void notify(ServerMessage serverMessage) {
        if (serverMessage.getServerMessageType() == LOAD_GAME) {
            currentGame = gson.fromJson(serverMessage.getGame(), ChessGame.class);
            printBoard(currentGame.getBoard(), currentTeamColor);
        }
        if (serverMessage.getMessage() != null) {
            System.out.println(serverMessage.getMessage());
        } else if (serverMessage.getMessage().contains("has resigned")){
            gameOver = true;
        }
    }
}