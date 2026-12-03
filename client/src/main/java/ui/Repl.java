package ui;

import chess.*;
import com.google.gson.Gson;
import model.AuthData;
import model.GameData;
import model.UserData;
import client.ServerFacade;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static ui.EscapeSequences.*;

public class Repl {

    // Board dimensions.
    private static final int BOARD_SIZE_IN_SQUARES = 8;

    // Padded characters.
    private static final String EMPTY = "   ";

    private static ServerFacade serverFacade;

    private static ChessGame currentGame;
    private static ChessGame.TeamColor playerColor;
    private static ArrayList<ChessPosition> highlights = new ArrayList<>();

    public void run(String url) {
        serverFacade = new ServerFacade(url);
        try (Scanner scanner = new Scanner(System.in)) {
            boolean running = true;
            while (running) {
                System.out.print("Enter your command: ");
                String input = scanner.nextLine();
                String[] command = input.split(" ");
                try {
                    switch (command[0]) {
                        case "register" -> register(command, scanner);
                        case "login" -> login(command, scanner);
                        case "quit" -> running = false;
                        case "help" -> helpPre(false);
                        default -> helpPre(true);
                    }
                } catch (Exception e) {
                    System.out.println(e.getMessage());
                }
            }

        }
    }

    private static void register(String[] command, Scanner scanner) {
        if (command.length < 4) {
            helpPre(true);
            return;
        }
        AuthData authData = serverFacade.register(new UserData(command[1], command[2], command[3]));
        System.out.printf("Welcome %s!%n", authData.getUsername());
        postLoginUI(authData);
    }

    private static void login(String[] command, Scanner scanner) {
        if (command.length < 3) {
            helpPre(true);
            return;
        }
        Map<String, String> loginRequest = Map.of(
                "username", command[1],
                "password", command[2]
        );
        AuthData authData = serverFacade.login(loginRequest);
        if (authData != null) {
            System.out.printf("Welcome %s!\n", authData.getUsername());
            postLoginUI(authData);
        }
    }

    private static void postLoginUI(AuthData authData) {
        Scanner scanner = new Scanner(System.in);
        postLoginLoop:
        while (true) {
            System.out.print("Enter your command: ");
            String input = scanner.nextLine();
            String[] command = input.split(" ");
            try {
                switch (command[0]) {
                    case "logout" -> {
                        logout(authData);
                        break postLoginLoop;
                    }
                    case "create" -> create(command, authData);
                    case "list" -> listGames(authData);
                    case "join" -> joinGame(command, authData, scanner);
                    case "observe" -> observeGame(command, authData, scanner);
                    case "help" -> helpPost(false);
                    default -> helpPost(true);
                }
            } catch (Exception e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private static void logout(AuthData authData) {
        serverFacade.logout(authData);
        System.out.println("logged out");
    }

    private static void create(String[] command, AuthData authData) {
        if (command.length < 2) {
            helpPost(true);
            return;
        }
        int gameID = serverFacade.createGame(authData, command[1]);
        System.out.printf("ID: %d    Name: %s \n", gameID, command[1]);
    }

    private static void listGames(AuthData authData) {
        GameData[] gameList = serverFacade.listGames(authData);
        for (var game : gameList) {
            System.out.printf("ID: %d    Name: %s \n", game.getGameID(), game.getGameName());
            System.out.printf("\tWHITE: %s\n",
                    (game.getWhiteUsername() == null) ? "none" : game.getWhiteUsername());
            System.out.printf("\tBLACK: %s\n",
                    (game.getBlackUsername() == null) ? "none" : game.getBlackUsername());
        }
    }

    private static void joinGame(String[] command, AuthData authData, Scanner scanner) {
        if (command.length < 3) {
            helpPost(true);
            return;
        }
        int id = 0;
        try {
            id = Integer.parseInt(command[1]);
        } catch (Exception e) {
            System.out.println("Error: ID must be a number");
            return;
        }
        ChessGame game = serverFacade.joinGame(authData, command[2], id);
        playGame(scanner, game, command[2], authData.getAuthToken(), id);
    }

    private static void observeGame(String[] command, AuthData authData, Scanner scanner) {
        if (command.length < 2) {
            helpPost(true);
            return;
        }
        int id = 0;
        try {
            id = Integer.parseInt(command[1]);
        } catch (Exception e) {
            System.out.println("Error: ID must be a number");
            return;
        }
        playGame(scanner, new ChessGame(), null, authData.getAuthToken(), id);
    }


    private static void helpPre(boolean unknown) {
        if (unknown) {
            System.out.println("Unknown command. Here are the available commands:");
        }
        System.out.println("""
                register <USERNAME> <PASSWORD> <EMAIL> - to create an account
                login <USERNAME> <PASSWORD> - to play chess
                quit - playing chess
                help - with commands
                """);
    }

    private static void helpPost(boolean unknown) {
        if (unknown) {
            System.out.println("Unknown command. Here are the available commands:");
        }
        System.out.println("""
                create <NAME> - a game
                list - games
                join <ID> <WHITE|BLACK> - a game
                observe <ID> - a game
                logout - when you are done
                help - with commands
                """);
    }

    private static void playGame(Scanner scanner, ChessGame game, String color, String authToken, int gameID) {
        try {
            serverFacade.startWebSocket(Repl::handleServerMessage);
            serverFacade.connect(authToken, gameID);
        } catch (Exception e) {
            System.out.println("Error: Failed to connect");
        }

        // Set Color
        if (Objects.equals(color, "WHITE")) {
            playerColor = ChessGame.TeamColor.WHITE;
        } else if (Objects.equals(color, "BLACK")) {
            playerColor = ChessGame.TeamColor.BLACK;
        }

        boolean playing = true;
        while (playing) {
            String input = scanner.nextLine();
            String[] command = input.split(" ");
            try {
                switch (command[0]) {
                    case "redraw" -> redraw(currentGame, playerColor);
                    case "leave" -> {
                        leave(authToken, gameID);
                        playing = false;
                    }
                    case "move" -> move(command, gameID, authToken, scanner);
                    case "resign" -> resign(scanner, authToken, gameID);
                    case "highlight" -> highlight(command);
                    case "help" -> helpInGame(false);
                    default -> helpInGame(true);
                }
            } catch (Exception e) {
                System.out.println(e.getMessage());
                prompt();
            }
        }
    }

    private static void highlight(String[] command) throws Exception {
        if (command.length < 2) {
            helpPost(true);
            return;
        }

        ChessPosition pos = toPosition(command[1]);
        if (currentGame.getBoard().getPiece(pos) == null) {
            throw new Exception("Error: no piece at " + command[1]);
        }

        highlights.add(pos);
        for (ChessMove move : currentGame.validMoves(pos)) {
            highlights.add(move.getEndPosition());
        }

        displayBoard(currentGame, playerColor == null ? ChessGame.TeamColor.WHITE : playerColor);

        highlights.clear();

        prompt();
    }

    private static void resign(Scanner scanner, String authToken, int gameID) throws Exception {
        System.out.print("Are you sure you want to resign? (y/n): ");
        String input = scanner.nextLine();
        if (Objects.equals(input, "y")) {
            serverFacade.resign(authToken, gameID);
        } else {
            prompt();
        }
    }

    private static void move(String[] command, int gameID, String authToken, Scanner scanner) throws Exception {
        if (command.length < 3) {
            helpPost(true);
            return;
        }

        ChessPosition start = toPosition(command[1]);
        ChessPosition end = toPosition(command[2]);
        ChessMove move = new ChessMove(start, end, null);

        // Check for premotion piece
        ChessPiece piece = currentGame.getBoard().getPiece(start);
        if (piece == null) {
            throw new Exception("No Piece at this position");
        }
        if (piece.getPieceType() == ChessPiece.PieceType.PAWN) {
            if (piece.getTeamColor() == ChessGame.TeamColor.WHITE) {
                if (end.getRow() == 8) {
                    move = premotion(scanner, start, end);
                }
            }
            if (piece.getTeamColor() == ChessGame.TeamColor.BLACK) {
                if (end.getRow() == 1) {
                    move = premotion(scanner, start, end);
                }
            }
        }

        serverFacade.makeMove(authToken, gameID, move);
    }

    private static ChessMove premotion(Scanner scanner, ChessPosition start, ChessPosition end) {
        System.out.println("Premote Pawn: ");
        System.out.println("Type: q, r, n, b (anything else will be a queen)");
        String input = scanner.nextLine();
        switch (input) {
            case "r" -> {
                return new ChessMove(start, end, ChessPiece.PieceType.ROOK);
            }
            case "n" -> {
                return new ChessMove(start, end, ChessPiece.PieceType.KNIGHT);
            }
            case "b" -> {
                return new ChessMove(start, end, ChessPiece.PieceType.BISHOP);
            }
            default -> {
                return new ChessMove(start, end, ChessPiece.PieceType.QUEEN);
            }
        }
    }

    private static ChessPosition toPosition(String loc) throws Exception {
        if (loc.length() > 2) {
            throw new Exception("Incorrect format");
        }
        int row;
        int col;
        switch (loc.charAt(0)) {
            case 'a' -> col = 1;
            case 'b' -> col = 2;
            case 'c' -> col = 3;
            case 'd' -> col = 4;
            case 'e' -> col = 5;
            case 'f' -> col = 6;
            case 'g' -> col = 7;
            case 'h' -> col = 8;
            default -> throw new Exception("Incorrect format");
        }
        try {
            row = Character.getNumericValue(loc.charAt(1));
        } catch (Exception e) {
            throw new Exception("Incorrect format");
        }

        return new ChessPosition(row, col);
    }

    private static void leave(String authToken, int gameID) throws Exception {
        serverFacade.leave(authToken, gameID);
        serverFacade.closeWebSocket();
        currentGame = null;
        playerColor = null;
        System.out.println("You've left the game");
    }

    private static void redraw(ChessGame game, ChessGame.TeamColor teamColor) {
        if (teamColor == null) {
            teamColor = ChessGame.TeamColor.WHITE;
        }
        displayBoard(game, teamColor);
        prompt();
    }

    private static void helpInGame(boolean unknown) {
        if (unknown) {
            System.out.println("Unknown command. Here are the available commands:");
        }
        System.out.println("""
                redraw - the game
                leave - the game
                move <From> <To> - make a move
                resign - from the game
                highlight <location> - possible moves
                help - with commands
                """);
        prompt();
    }

    private static void handleServerMessage(String json) {
        Gson gson = new Gson();
        ServerMessage message = gson.fromJson(json, ServerMessage.class);
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                LoadGameMessage load = gson.fromJson(json, LoadGameMessage.class);
                currentGame = new ChessGame();
                currentGame.fromFEN(load.getGame());
                displayBoard(currentGame, playerColor == null ? ChessGame.TeamColor.WHITE : playerColor);
            }
            case NOTIFICATION -> System.out.println(gson.fromJson(json, NotificationMessage.class).getMessage());
            case ERROR -> System.out.println(gson.fromJson(json, ErrorMessage.class).getErrorMessage());
        }
        // New command for race condition
        prompt();
    }

    private static void prompt() {
        System.out.print("Enter your command: ");
    }

    private static void displayBoard(ChessGame game, ChessGame.TeamColor color) {
        var out = new PrintStream(System.out, true, StandardCharsets.UTF_8);

        out.println();
        out.print(ERASE_SCREEN);

        printChessBoard(out, game, color);

        out.print(SET_BG_COLOR_BLACK);
        out.print(SET_TEXT_COLOR_WHITE);

        out.print(RESET_BG_COLOR);
        out.print(RESET_TEXT_COLOR);
    }

    private static void setWhite(PrintStream out) {
        out.print(SET_BG_COLOR_WHITE);
        out.print(SET_TEXT_COLOR_WHITE);
    }

    private static void setRed(PrintStream out) {
        out.print(SET_BG_COLOR_RED);
        out.print(SET_TEXT_COLOR_RED);
    }

    private static void setBlack(PrintStream out) {
        out.print(SET_BG_COLOR_BLACK);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private static void setBlue(PrintStream out) {
        out.print(SET_BG_COLOR_BLUE);
        out.print(SET_TEXT_COLOR_BLACK);
    }

    private static void printPlayer(PrintStream out, String player) {
        out.print(SET_TEXT_COLOR_BLACK);

        out.print(" ");
        out.print(player);
        out.print(" ");
    }

    private static void drawSquare(PrintStream out, ChessBoard board, int row, int col) {
        if (board.getPiece(new ChessPosition(row, col)) == null) {
            printPlayer(out, " ");
            return;
        }
        String letter;
        switch (board.getPiece(new ChessPosition(row, col)).getPieceType()) {
            case PAWN -> letter = "p";
            case KING -> letter = "k";
            case QUEEN -> letter = "q";
            case ROOK -> letter = "r";
            case BISHOP -> letter = "b";
            case KNIGHT -> letter = "n";
            default -> letter = " ";
        }

        if (board.getPiece(new ChessPosition(row, col)).getTeamColor() == ChessGame.TeamColor.WHITE) {
            letter = letter.toUpperCase();
        }

        printPlayer(out, letter);
    }

    private static void printCross(PrintStream out, int row, ChessGame game, ChessGame.TeamColor color) {
        ChessBoard board = game.getBoard();
        for (int i = 0; i < BOARD_SIZE_IN_SQUARES; i++) {
            int col = (color == ChessGame.TeamColor.BLACK) ? BOARD_SIZE_IN_SQUARES - i : i + 1;
            ChessPosition pos = new ChessPosition(row, col);
            if (highlights.contains(pos)) {
                out.print(SET_BG_COLOR_YELLOW);
            } else if ((row + col) % 2 == 0) {
                setRed(out);
            } else {
                setWhite(out);
            }
            drawSquare(out, board, row, col);
        }
    }

    private static void printChessBoard(PrintStream out, ChessGame game, ChessGame.TeamColor color) {
        List<String> letters = List.of(new String[]{"a", "b", "c", "d", "e", "f", "g", "h"});
        List<String> revLetters = List.of(new String[]{"h", "g", "f", "e", "d", "c", "b", "a"});

        // Header
        setBlue(out);
        out.print(EMPTY.repeat(1));

        if (color == ChessGame.TeamColor.WHITE) {
            for (var letter : letters) {
                printPlayer(out, letter);
            }

            setBlue(out);
            out.print(EMPTY.repeat(1));
            setBlack(out);
            out.println();

            for (int i = BOARD_SIZE_IN_SQUARES; i > 0; i--) {
                printLines(out, i, game, color);
            }

            setBlue(out);
            out.print(EMPTY.repeat(1));

            for (var letter : letters) {
                printPlayer(out, letter);
            }
        } else {
            for (var letter : revLetters) {
                printPlayer(out, letter);
            }

            setBlue(out);
            out.print(EMPTY.repeat(1));
            setBlack(out);
            out.println();

            for (int i = 1; i < BOARD_SIZE_IN_SQUARES + 1; i++) {
                printLines(out, i, game, color);
            }

            setBlue(out);
            out.print(EMPTY.repeat(1));

            for (var letter : revLetters) {
                printPlayer(out, letter);
            }
        }

        setBlue(out);
        out.print(EMPTY.repeat(1));
        setBlack(out);
        out.println();
    }

    private static void printLines(PrintStream out, int row, ChessGame game, ChessGame.TeamColor color) {
        setBlue(out);
        printPlayer(out, "%d".formatted(row));

        printCross(out, row, game, color);

        setBlue(out);
        printPlayer(out, "%d".formatted(row));

        setBlack(out);
        out.println();
    }
}
