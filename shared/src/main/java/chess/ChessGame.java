package chess;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;

/**
 * A class that can manage a chess game, making moves on a board
 * <p>
 * Note: You can add to this class, but you may not alter
 * signature of the existing methods.
 */
public class ChessGame {

    private TeamColor turn = TeamColor.WHITE;
    private ChessBoard board = new ChessBoard();
    private boolean gameOver = false;

    public ChessGame() {
        board.resetBoard();
    }

    public ChessGame(ChessBoard board) {
        this.board = board;
    }

    /**
     * @return Which team's turn it is
     */
    public TeamColor getTeamTurn() {
        return turn;
    }

    /**
     * Sets which teams turn it is
     *
     * @param team the team whose turn it is
     */
    public void setTeamTurn(TeamColor team) {
        turn = team;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public void setGameOver() {
        gameOver = true;
    }

    /**
     * Enum identifying the 2 possible teams in a chess game
     */
    public enum TeamColor {
        WHITE,
        BLACK
    }

    private ChessPosition infiniteMoves(int[] dir, ChessPosition myPosition, TeamColor myColor) {
        int row = myPosition.getRow();
        int col = myPosition.getColumn();

        while (myPosition.moveInbounds(row + dir[0], col + dir[1])) {
            row += dir[0];
            col += dir[1];

            ChessPosition check = new ChessPosition(row, col);
            ChessPiece endPiece = board.getPiece(check);
            if (endPiece != null) {
                if (!(endPiece.getTeamColor().equals(myColor))) {
                    return check;
                }
                if (endPiece.getPieceType() == ChessPiece.PieceType.KING) {
                    continue;
                }
                return null;
            }
        }
        return null;
    }

    private ArrayList<ChessPosition> finiteMove(int[][] moves, ChessPiece.PieceType pieceType, ChessPosition myPosition, TeamColor myColor) {
        ArrayList<ChessPosition> moveList = new ArrayList<>();
        for (var move : moves) {
            if (!myPosition.moveInbounds(myPosition.getRow() + move[0], myPosition.getColumn() + move[1])) {
                continue;
            }
            var check = board.getPiece(new ChessPosition(myPosition.getRow() + move[0], myPosition.getColumn() + move[1]));
            if (check != null && check.getTeamColor() != myColor) {
                ChessPiece.PieceType type = check.getPieceType();
                if (type == pieceType) {
                    moveList.add(new ChessPosition(myPosition.getRow() + move[0], myPosition.getColumn() + move[1]));
                }
            }
        }
        return moveList;
    }

    private ArrayList<ChessPosition> pinSet(TeamColor myColor, ChessPosition myPosition) {
        int[][] strait = {
                {1, 0},
                {0, 1},
                {-1, 0},
                {0, -1}
        };
        int[][] knight = {
                {1, 2},
                {1, -2},
                {2, 1},
                {-2, 1},
                {-1, 2},
                {-1, -2},
                {2, -1},
                {-2, -1}
        };
        int[][] diagonal = {
                {1, 1},
                {1, -1},
                {-1, 1},
                {-1, -1}
        };
        int[][] king = {
                {1, 1},
                {1, -1},
                {-1, 1},
                {-1, -1},
                {1, 0},
                {0, 1},
                {-1, 0},
                {0, -1}
        };

        int[][] pawn = myColor == TeamColor.WHITE
                ? new int[][]{{1, 1}, {1, -1}}
                : new int[][]{{-1, 1}, {-1, -1}};


        ArrayList<ChessPosition> moveList = new ArrayList<>();
        for (var move : diagonal) {
            var check = infiniteMoves(move, myPosition, myColor);
            if (check != null) {
                ChessPiece.PieceType type = board.getPiece(check).getPieceType();
                if (type == ChessPiece.PieceType.QUEEN || type == ChessPiece.PieceType.BISHOP) {
                    moveList.add(check);
                }
            }
        }
        for (var move : strait) {
            var check = infiniteMoves(move, myPosition, myColor);
            if (check != null) {
                ChessPiece.PieceType type = board.getPiece(check).getPieceType();
                if (type == ChessPiece.PieceType.QUEEN || type == ChessPiece.PieceType.ROOK) {
                    moveList.add(check);
                }
            }
        }
        moveList.addAll(finiteMove(knight, ChessPiece.PieceType.KNIGHT, myPosition, myColor));
        moveList.addAll(finiteMove(king, ChessPiece.PieceType.KING, myPosition, myColor));
        moveList.addAll(finiteMove(pawn, ChessPiece.PieceType.PAWN, myPosition, myColor));
        return moveList;
    }

    /**
     * Gets all valid moves for a piece at the given location
     *
     * @param startPosition the piece to get valid moves for
     * @return Set of valid moves for requested piece, or null if no piece at
     * startPosition
     */
    public Collection<ChessMove> validMoves(ChessPosition startPosition) {
        ArrayList<ChessMove> validMoves = new ArrayList<>();
        TeamColor myColor = board.getPiece(startPosition).getTeamColor();
        ChessPiece myPiece = board.getPiece(startPosition);

        Collection<ChessMove> myMoves = myPiece.pieceMoves(board, startPosition);
        for (var move : myMoves) {
            ChessBoard myBoard = new ChessBoard(board);
            myBoard.movePiece(move, myPiece);
            ChessGame myGame = new ChessGame(myBoard);
            if (!myGame.isInCheck(myColor)) {
                validMoves.add(move);
            }
        }
        return validMoves;
    }

    /**
     * Makes a move in the chess game
     *
     * @param move chess move to perform
     * @throws InvalidMoveException if move is invalid
     */
    public void makeMove(ChessMove move) throws InvalidMoveException {
        ChessPiece piece = board.getPiece(move.getStartPosition());
        if (piece == null) {
            throw new InvalidMoveException();
        }
        if (piece.getTeamColor() != turn) {
            throw new InvalidMoveException();
        }
        Collection<ChessMove> validMovesList = validMoves(move.getStartPosition());
        if (validMovesList.contains(move)) {
            if (move.getPromotionPiece() != null) {
                board.movePiece(move, new ChessPiece(turn, move.getPromotionPiece()));
            } else {
                board.movePiece(move, piece);
            }
            if (turn == TeamColor.WHITE) {
                turn = TeamColor.BLACK;
            } else {
                turn = TeamColor.WHITE;
            }
        } else {
            throw new InvalidMoveException();
        }
    }

    /**
     * Determines if the given team is in check
     *
     * @param teamColor which team to check for check
     * @return True if the specified team is in check
     */
    public boolean isInCheck(TeamColor teamColor) {
        ChessPosition myPosition = findKing(teamColor);
        ArrayList<ChessPosition> moveList = pinSet(teamColor, myPosition);
        return !moveList.isEmpty();
    }

    public boolean isPositionInCheck(TeamColor teamColor, ChessPosition myPosition) {
        ArrayList<ChessPosition> moveList = pinSet(teamColor, myPosition);
        return !moveList.isEmpty();
    }

    private ChessPosition findKing(TeamColor teamColor) {
        for (int i = 1; i < 9; i++) {
            for (int j = 1; j < 9; j++) {
                ChessPosition check = new ChessPosition(i, j);
                if (board.getPiece(check) != null) {
                    if (board.getPiece(check).getPieceType() == ChessPiece.PieceType.KING && board.getPiece(check).getTeamColor() == teamColor) {
                        return check;
                    }
                }
            }
        }
        return null;
    }

    private boolean hasNoValidMoves(TeamColor teamColor) {
        ChessPosition kingPosition = findKing(teamColor);
        Collection<ChessMove> kingMoves = board.getPiece(kingPosition).pieceMoves(board, kingPosition);
        for (var move : kingMoves) {
            if (!isPositionInCheck(teamColor, move.getEndPosition())) {
                return false;
            }
        }
        ArrayList<ChessMove> validMovesList = new ArrayList<>();
        for (int i = 1; i < 9; i++) {
            for (int j = 1; j < 9; j++) {
                ChessPosition check = new ChessPosition(i, j);
                ChessPiece piece = board.getPiece(check);
                if (piece != null) {
                    if (piece.getTeamColor() == teamColor) {
                        validMovesList.addAll(validMoves(check));
                    }
                }
            }
        }
        return validMovesList.isEmpty();
    }

    public String toFEN() {
        ChessBoard board = this.getBoard();
        StringBuilder fen = new StringBuilder();
        for (int i = 8; i > 0; i--) {
            int space = 0;
            for (int j = 1; j < board.squares[0].length + 1; j++) {
                if (board.getPiece(new ChessPosition(i, j)) == null) {
                    space++;
                } else {
                    if (space > 0) {
                        fen.append(space);
                        space = 0;
                    }
                    Character piece;
                    switch (board.getPiece(new ChessPosition(i, j)).getPieceType()) {
                        case ROOK -> piece = 'R';
                        case KNIGHT -> piece = 'N';
                        case BISHOP -> piece = 'B';
                        case KING -> piece = 'K';
                        case QUEEN -> piece = 'Q';
                        default -> piece = 'P';
                    }
                    if (board.getPiece(new ChessPosition(i, j)).getTeamColor() == ChessGame.TeamColor.BLACK) {
                        piece = Character.toLowerCase(piece);
                    }
                    fen.append(piece);
                }
            }
            if (space > 0) {
                fen.append(space);
            }
            if (i > 1) {
                fen.append('/');
            }
        }
        fen.append(' ');
        if (this.getTeamTurn() == ChessGame.TeamColor.WHITE) {
            fen.append('w');
        } else {
            fen.append('b');
        }
        if (gameOver) {
            fen.append(" over");
        }
        return fen.toString();
    }

    public void fromFEN(String fen) {
        board.fenBoard(fen);

        String[] parts = fen.split(" ");
        if (parts.length > 1 && parts[1].equals("b")) {
            turn = TeamColor.BLACK;
        } else {
            turn = TeamColor.WHITE;
        }
        gameOver = parts.length > 2 && parts[2].equals("over");
    }

    /**
     * Determines if the given team is in checkmate
     *
     * @param teamColor which team to check for checkmate
     * @return True if the specified team is in checkmate
     */
    public boolean isInCheckmate(TeamColor teamColor) {
        return isInCheck(teamColor) && hasNoValidMoves(teamColor);
    }

    /**
     * Determines if the given team is in stalemate, which here is defined as having
     * no valid moves while not in check.
     *
     * @param teamColor which team to check for stalemate
     * @return True if the specified team is in stalemate, otherwise false
     */
    public boolean isInStalemate(TeamColor teamColor) {
        return !isInCheck(teamColor) && hasNoValidMoves(teamColor);
    }

    /**
     * Sets this game's chessboard to a given board
     *
     * @param board the new board to use
     */
    public void setBoard(ChessBoard board) {
        this.board = board;
    }

    /**
     * Gets the current chessboard
     *
     * @return the chessboard
     */
    public ChessBoard getBoard() {
        return board;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ChessGame chessGame = (ChessGame) o;
        return turn == chessGame.turn && Objects.equals(board, chessGame.board);
    }

    @Override
    public int hashCode() {
        return Objects.hash(turn, board);
    }
}
