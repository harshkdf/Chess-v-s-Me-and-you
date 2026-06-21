package com.example

import android.os.Bundle
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import androidx.compose.foundation.isSystemInDarkTheme

import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import android.view.SoundEffectConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

// --- Models ---
enum class PieceColor { WHITE, BLACK }
enum class PieceType(val symbol: String) {
    PAWN("♟"), ROOK("♜"), KNIGHT("♞"), BISHOP("♝"), QUEEN("♛"), KING("♚")
}
data class Piece(val type: PieceType, val color: PieceColor)
data class Position(val row: Int, val col: Int)

enum class ScreenType { LOGIN, MENU, GAME }
enum class GameMode { TWO_PLAYER, COMPUTER }

enum class AppThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }
enum class BoardTheme(val lightColor: Color, val darkColor: Color, val label: String) {
    CLASSIC(Color(0xFFF0D9B5), Color(0xFFB58863), "Classic Wood"),
    MONOCHROME(Color(0xFFFFFFFF), Color(0xFF808080), "Monochrome"),
    NEON(Color(0xFFE0FFFF), Color(0xFF00CED1), "Neon"),
    NATURE(Color(0xFFFFFFDD), Color(0xFF86A666), "Nature"),
    CUSTOM(Color(0xFFE2E2E2), Color(0xFF4B4B4B), "Custom")
}

fun createInitialBoard(): Map<Position, Piece> {
    val board = mutableMapOf<Position, Piece>()
    val backRank = listOf(
        PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
        PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
    )
    for (col in 0..7) {
        board[Position(0, col)] = Piece(backRank[col], PieceColor.BLACK)
        board[Position(1, col)] = Piece(PieceType.PAWN, PieceColor.BLACK)
        board[Position(6, col)] = Piece(PieceType.PAWN, PieceColor.WHITE)
        board[Position(7, col)] = Piece(backRank[col], PieceColor.WHITE)
    }
    return board
}

fun mapToFEN(board: Map<Position, Piece>): String {
    val sb = StringBuilder()
    for (row in 0..7) {
        for (col in 0..7) {
            val piece = board[Position(row, col)]
            if (piece == null) {
                sb.append('-')
            } else {
                val char = when (piece.type) {
                    PieceType.PAWN -> 'p'
                    PieceType.ROOK -> 'r'
                    PieceType.KNIGHT -> 'n'
                    PieceType.BISHOP -> 'b'
                    PieceType.QUEEN -> 'q'
                    PieceType.KING -> 'k'
                }
                sb.append(if (piece.color == PieceColor.WHITE) char.uppercaseChar() else char)
            }
        }
    }
    return sb.toString()
}

fun fenToMap(fen: String): Map<Position, Piece> {
    val board = mutableMapOf<Position, Piece>()
    if (fen.length != 64) return createInitialBoard() // fallback
    for (index in fen.indices) {
        val char = fen[index]
        if (char != '-') {
            val color = if (char.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
            val type = when (char.lowercaseChar()) {
                'p' -> PieceType.PAWN
                'r' -> PieceType.ROOK
                'n' -> PieceType.KNIGHT
                'b' -> PieceType.BISHOP
                'q' -> PieceType.QUEEN
                'k' -> PieceType.KING
                else -> PieceType.PAWN
            }
            val row = index / 8
            val col = index % 8
            board[Position(row, col)] = Piece(type, color)
        }
    }
    return board
}


// --- Logic ---
fun getValidMoves(board: Map<Position, Piece>, piecePos: Position, checkSafety: Boolean = true): List<Position> {
    val piece = board[piecePos] ?: return emptyList()
    val validMoves = mutableListOf<Position>()
    val directions = mutableListOf<Pair<Int, Int>>()
    var maxSteps = 0

    when (piece.type) {
        PieceType.PAWN -> {
            val dir = if (piece.color == PieceColor.WHITE) -1 else 1
            val startRow = if (piece.color == PieceColor.WHITE) 6 else 1

            var target = Position(piecePos.row + dir, piecePos.col)
            if (target.row in 0..7 && board[target] == null) {
                validMoves.add(target)
                if (piecePos.row == startRow) {
                    target = Position(piecePos.row + 2 * dir, piecePos.col)
                    if (board[target] == null) {
                        validMoves.add(target)
                    }
                }
            }

            for (cOffset in listOf(-1, 1)) {
                target = Position(piecePos.row + dir, piecePos.col + cOffset)
                if (target.row in 0..7 && target.col in 0..7) {
                    val targetPiece = board[target]
                    if (targetPiece != null && targetPiece.color != piece.color) {
                        validMoves.add(target)
                    }
                }
            }
        }
        PieceType.KNIGHT -> {
            val knightMoves = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
            for (m in knightMoves) {
                val target = Position(piecePos.row + m.first, piecePos.col + m.second)
                if (target.row in 0..7 && target.col in 0..7) {
                    val targetPiece = board[target]
                    if (targetPiece == null || targetPiece.color != piece.color) {
                        validMoves.add(target)
                    }
                }
            }
        }
        PieceType.KING -> {
            directions.addAll(listOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1))
            maxSteps = 1
        }
        PieceType.ROOK -> {
            directions.addAll(listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1))
            maxSteps = 7
        }
        PieceType.BISHOP -> {
            directions.addAll(listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1))
            maxSteps = 7
        }
        PieceType.QUEEN -> {
            directions.addAll(listOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1))
            maxSteps = 7
        }
    }

    if (maxSteps > 0) {
        for (dir in directions) {
            for (step in 1..maxSteps) {
                val target = Position(piecePos.row + dir.first * step, piecePos.col + dir.second * step)
                if (target.row !in 0..7 || target.col !in 0..7) break
                val targetPiece = board[target]
                if (targetPiece == null) {
                    validMoves.add(target)
                } else {
                    if (targetPiece.color != piece.color) {
                        validMoves.add(target)
                    }
                    break
                }
            }
        }
    }

    if (!checkSafety) return validMoves

    return validMoves.filter { move ->
        val newBoard = board.toMutableMap()
        newBoard[move] = newBoard.remove(piecePos)!!
        !isKingInCheck(newBoard, piece.color)
    }
}

fun isKingInCheck(board: Map<Position, Piece>, color: PieceColor): Boolean {
    val kingPos = board.entries.firstOrNull { it.value.type == PieceType.KING && it.value.color == color }?.key
        ?: return false

    for ((pos, piece) in board) {
        if (piece.color != color) {
            val enemyMoves = getValidMoves(board, pos, checkSafety = false)
            if (enemyMoves.contains(kingPos)) return true
        }
    }
    return false
}

fun isCheckmate(board: Map<Position, Piece>, color: PieceColor): Boolean {
    if (!isKingInCheck(board, color)) return false
    for ((pos, piece) in board) {
        if (piece.color == color) {
            if (getValidMoves(board, pos).isNotEmpty()) return false
        }
    }
    return true
}

fun isStalemate(board: Map<Position, Piece>, color: PieceColor): Boolean {
    if (isKingInCheck(board, color)) return false
    for ((pos, piece) in board) {
        if (piece.color == color) {
            if (getValidMoves(board, pos).isNotEmpty()) return false
        }
    }
    return true
}

// --- ViewModels ---

data class AppState(
    val currentScreen: ScreenType = ScreenType.LOGIN,
    val playerName: String = "",
    val gameMode: GameMode = GameMode.TWO_PLAYER,
    val appTheme: AppThemeMode = AppThemeMode.SYSTEM,
    val boardTheme: BoardTheme = BoardTheme.CLASSIC,
    val customLightColor: Long = 0xFFE2E2E2,
    val customDarkColor: Long = 0xFF4B4B4B,
    val customImageUri: String = ""
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val appStateDao = AppDatabase.getDatabase(application).appStateDao()
    private val _appState = MutableStateFlow(AppState())
    val appState: StateFlow<AppState> = _appState.asStateFlow()

    private var lastEntity: AppStateEntity? = null

    init {
        viewModelScope.launch {
            appStateDao.getAppState().collect { entity ->
                lastEntity = entity
                if (entity != null) {
                    _appState.update { 
                        it.copy(
                            currentScreen = runCatching { ScreenType.valueOf(entity.currentScreen) }.getOrDefault(ScreenType.LOGIN),
                            playerName = entity.playerName,
                            gameMode = runCatching { GameMode.valueOf(entity.gameMode) }.getOrDefault(GameMode.TWO_PLAYER),
                            appTheme = runCatching { AppThemeMode.valueOf(entity.appTheme) }.getOrDefault(AppThemeMode.SYSTEM),
                            boardTheme = runCatching { BoardTheme.valueOf(entity.boardTheme) }.getOrDefault(BoardTheme.CLASSIC),
                            customLightColor = entity.customLightColor.takeIf { it != 0L } ?: 0xFFE2E2E2,
                            customDarkColor = entity.customDarkColor.takeIf { it != 0L } ?: 0xFF4B4B4B,
                            customImageUri = entity.customImageUri
                        )
                    }
                }
            }
        }
    }

    private fun saveState() {
        val state = _appState.value
        viewModelScope.launch {
            val defaultEntity = AppStateEntity(
                id = 1,
                currentScreen = ScreenType.LOGIN.name,
                playerName = "",
                gameMode = GameMode.TWO_PLAYER.name,
                appTheme = AppThemeMode.SYSTEM.name,
                boardTheme = BoardTheme.CLASSIC.name,
                customLightColor = 0xFFE2E2E2,
                customDarkColor = 0xFF4B4B4B,
                customImageUri = "",
                boardHistory = "",
                board = "",
                turn = ""
            )
            appStateDao.insertAppStateIfNotExist(defaultEntity)
            appStateDao.updateAppInfo(
                state.currentScreen.name,
                state.playerName,
                state.gameMode.name,
                state.appTheme.name,
                state.boardTheme.name,
                state.customLightColor,
                state.customDarkColor,
                state.customImageUri
            )
        }
    }

    fun login(name: String) {
        if (name.isNotBlank()) {
            _appState.update { it.copy(playerName = name, currentScreen = ScreenType.MENU) }
            saveState()
        }
    }

    fun selectMode(mode: GameMode) {
        _appState.update { it.copy(gameMode = mode, currentScreen = ScreenType.GAME) }
        saveState()
    }

    fun goToMenu() {
        _appState.update { it.copy(currentScreen = ScreenType.MENU) }
        saveState()
    }
    
    fun setAppTheme(theme: AppThemeMode) {
        _appState.update { it.copy(appTheme = theme) }
        saveState()
    }
    
    fun setBoardTheme(theme: BoardTheme) {
        _appState.update { it.copy(boardTheme = theme) }
        saveState()
    }
    
    fun setCustomThemeSettings(lightCol: Long, darkCol: Long, uri: String) {
        _appState.update { it.copy(customLightColor = lightCol, customDarkColor = darkCol, customImageUri = uri) }
        saveState()
    }
}

data class GameState(
    val board: Map<Position, Piece> = createInitialBoard(),
    val turn: PieceColor = PieceColor.WHITE,
    val selectedPos: Position? = null,
    val validMoves: List<Position> = emptyList(),
    val isCheckmate: Boolean = false,
    val isStalemate: Boolean = false,
    val winner: PieceColor? = null,
    val history: List<Pair<Map<Position, Piece>, PieceColor>> = emptyList()
)

class ChessViewModel(application: Application) : AndroidViewModel(application) {
    private val appStateDao = AppDatabase.getDatabase(application).appStateDao()
    private val _uiState = MutableStateFlow(GameState())
    val uiState: StateFlow<GameState> = _uiState.asStateFlow()

    private var currentMode: GameMode = GameMode.TWO_PLAYER
    private var isInitialized = false

    private var lastEntity: AppStateEntity? = null

    init {
        viewModelScope.launch {
            appStateDao.getAppState().collect { entity ->
                lastEntity = entity
                if (entity != null && !isInitialized) {
                    isInitialized = true
                    if (entity.board.isNotEmpty()) {
                        val retrievedBoard = fenToMap(entity.board)
                        val retrievedTurn = runCatching { PieceColor.valueOf(entity.turn) }.getOrDefault(PieceColor.WHITE)
                        
                        val historyList = mutableListOf<Pair<Map<Position, Piece>, PieceColor>>()
                        if (entity.boardHistory.isNotEmpty()) {
                            val chunks = entity.boardHistory.split("|")
                            for (chunk in chunks) {
                                val parts = chunk.split(",")
                                if (parts.size == 2) {
                                    historyList.add(fenToMap(parts[0]) to runCatching { PieceColor.valueOf(parts[1]) }.getOrDefault(PieceColor.WHITE))
                                }
                            }
                        }

                        _uiState.update {
                            it.copy(
                                board = retrievedBoard,
                                turn = retrievedTurn,
                                history = historyList,
                                isCheckmate = isCheckmate(retrievedBoard, retrievedTurn),
                                isStalemate = isStalemate(retrievedBoard, retrievedTurn)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun saveGameState() {
        val state = _uiState.value
        viewModelScope.launch {
            val historyString = state.history.joinToString("|") { 
                "${mapToFEN(it.first)},${it.second.name}" 
            }
            val defaultEntity = AppStateEntity(
                id = 1,
                currentScreen = ScreenType.LOGIN.name,
                playerName = "",
                gameMode = GameMode.TWO_PLAYER.name,
                appTheme = AppThemeMode.SYSTEM.name,
                boardTheme = BoardTheme.CLASSIC.name,
                customLightColor = 0xFFE2E2E2,
                customDarkColor = 0xFF4B4B4B,
                customImageUri = "",
                boardHistory = "",
                board = "",
                turn = ""
            )
            appStateDao.insertAppStateIfNotExist(defaultEntity)
            appStateDao.updateGameInfo(
                historyString,
                mapToFEN(state.board),
                state.turn.name
            )
        }
    }


    fun startGame(mode: GameMode) {
        currentMode = mode
        resetGame()
    }

    fun onSquareClicked(pos: Position) {
        val state = _uiState.value
        if (state.isCheckmate || state.isStalemate) return

        // In AI mode, ignore clicks if it's black's turn
        if (currentMode == GameMode.COMPUTER && state.turn == PieceColor.BLACK) return

        val clickedPiece = state.board[pos]

        if (state.validMoves.contains(pos) && state.selectedPos != null) {
            applyMove(state.selectedPos, pos)
            return
        }

        if (clickedPiece != null && clickedPiece.color == state.turn) {
            _uiState.update {
                it.copy(
                    selectedPos = pos,
                    validMoves = getValidMoves(state.board, pos)
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedPos = null,
                    validMoves = emptyList()
                )
            }
        }
    }

    private fun applyMove(from: Position, to: Position) {
        _uiState.update { state ->
            val newHistory = state.history + (state.board to state.turn)
            val newBoard = state.board.toMutableMap()
            var piece = newBoard.remove(from)!!

            if (piece.type == PieceType.PAWN && (to.row == 0 || to.row == 7)) {
                piece = Piece(PieceType.QUEEN, piece.color)
            }

            newBoard[to] = piece

            val nextTurn = if (state.turn == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
            val checkmate = isCheckmate(newBoard, nextTurn)
            val stalemate = isStalemate(newBoard, nextTurn)

            state.copy(
                board = newBoard,
                turn = nextTurn,
                selectedPos = null,
                validMoves = emptyList(),
                isCheckmate = checkmate,
                isStalemate = stalemate,
                winner = if (checkmate) state.turn else null,
                history = newHistory
            )
        }
        
        saveGameState()

        // Trigger AI Turn if necessary
        if (currentMode == GameMode.COMPUTER && _uiState.value.turn == PieceColor.BLACK && !_uiState.value.isCheckmate && !_uiState.value.isStalemate) {
            viewModelScope.launch {
                delay(500) // Small delay to make it feel natural
                makeComputerMove()
            }
        }
    }

    private fun makeComputerMove() {
        val state = _uiState.value
        val allMoves = mutableListOf<Pair<Position, Position>>()
        for ((pos, piece) in state.board) {
            if (piece.color == PieceColor.BLACK) {
                val moves = getValidMoves(state.board, pos)
                for (move in moves) {
                    allMoves.add(pos to move)
                }
            }
        }
        if (allMoves.isEmpty()) return

        // Prefer capturing
        val capturingMoves = allMoves.filter { state.board[it.second] != null }
        val move = if (capturingMoves.isNotEmpty()) {
            capturingMoves.random()
        } else {
            allMoves.random()
        }

        applyMove(move.first, move.second)
    }

    fun resetGame() {
        _uiState.value = GameState()
        saveGameState()
    }
    
    fun undoMove() {
        val state = _uiState.value
        if (state.history.isEmpty()) return
        
        val modesToUndo = if (currentMode == GameMode.COMPUTER && state.turn == PieceColor.WHITE) {
            if (state.history.size >= 2) 2 else 1
        } else {
            1
        }
        
        if (state.history.size < modesToUndo) return

        val targetHistoryState = state.history[state.history.size - modesToUndo]
        val newHistory = state.history.dropLast(modesToUndo)

        _uiState.update { 
            it.copy(
                board = targetHistoryState.first,
                turn = targetHistoryState.second,
                selectedPos = null,
                validMoves = emptyList(),
                isCheckmate = isCheckmate(targetHistoryState.first, targetHistoryState.second),
                isStalemate = isStalemate(targetHistoryState.first, targetHistoryState.second),
                winner = null,
                history = newHistory
            )
        }
        saveGameState()
    }
}

// --- UI ---
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val appViewModel: AppViewModel = viewModel()
            val appState by appViewModel.appState.collectAsState()

            val isDarkTheme = when (appState.appTheme) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                        when (appState.currentScreen) {
                            ScreenType.LOGIN -> LoginScreen(onLogin = { appViewModel.login(it) })
                            ScreenType.MENU -> MenuScreen(
                                appState = appState,
                                onModeSelect = { appViewModel.selectMode(it) },
                                onAppThemeChange = { appViewModel.setAppTheme(it) },
                                onBoardThemeChange = { appViewModel.setBoardTheme(it) },
                                onCustomThemeUpdate = { uri -> appViewModel.setCustomThemeSettings(appState.customLightColor, appState.customDarkColor, uri) }
                            )
                            ScreenType.GAME -> {
                                val chessViewModel: ChessViewModel = viewModel()
                                LaunchedEffect(appState.gameMode) {
                                    chessViewModel.startGame(appState.gameMode)
                                }
                                ChessApp(
                                    viewModel = chessViewModel,
                                    appState = appState,
                                    onBackToMenu = { appViewModel.goToMenu() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoginScreen(onLogin: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.Person, contentDescription = "Login", modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(16.dp))
        Text("Welcome to Chess", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Please enter your name to continue", style = MaterialTheme.typography.bodyMedium, color = MaterialColor.onSurfaceVariant())
        Spacer(modifier = Modifier.height(32.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Player Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = { onLogin(name) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Login")
        }
    }
}

@Composable
fun MaterialColor.Companion.onSurfaceVariant() = MaterialTheme.colorScheme.onSurfaceVariant
class MaterialColor { companion object }

@Composable
fun MenuScreen(
    appState: AppState,
    onModeSelect: (GameMode) -> Unit,
    onAppThemeChange: (AppThemeMode) -> Unit,
    onBoardThemeChange: (BoardTheme) -> Unit,
    onCustomThemeUpdate: (String) -> Unit
) {
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            if (uri != null) {
                onCustomThemeUpdate(uri.toString())
            }
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Hello, ${appState.playerName}!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Select a game mode", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(48.dp))
        
        Button(
            onClick = { onModeSelect(GameMode.COMPUTER) },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Play vs Computer")
        }
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
            onClick = { onModeSelect(GameMode.TWO_PLAYER) },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("2 Player Mode")
        }
        
        Spacer(modifier = Modifier.height(48.dp))
        
        Text("App Theme", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            AppThemeMode.values().forEach { mode ->
                FilterChip(
                    selected = appState.appTheme == mode,
                    onClick = { onAppThemeChange(mode) },
                    label = { Text(mode.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        
        Text("Board Theme", style = MaterialTheme.typography.titleMedium)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            BoardTheme.values().forEach { theme ->
                FilterChip(
                    selected = appState.boardTheme == theme,
                    onClick = { 
                        onBoardThemeChange(theme) 
                        if (theme == BoardTheme.CUSTOM) {
                            imagePicker.launch("image/*")
                        }
                    },
                    label = { Text(theme.label) },
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
fun ChessApp(viewModel: ChessViewModel, appState: AppState, onBackToMenu: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    val view = LocalView.current
    
    LaunchedEffect(state.history.size) {
        if (state.history.isNotEmpty()) {
            view.playSoundEffect(SoundEffectConstants.CLICK)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Chess v/s Me and You",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Status
        val isGameOver = state.isCheckmate || state.isStalemate
        val statusText = when {
            state.isCheckmate -> {
                if (appState.gameMode == GameMode.COMPUTER) {
                    if (state.winner == PieceColor.WHITE) "Congratulations ${appState.playerName}!" else "Try again!"
                } else {
                    val winnerName = if (state.winner == PieceColor.WHITE) appState.playerName else "Player 2"
                    "Congratulations $winnerName!"
                }
            }
            state.isStalemate -> {
                "Stalemate! It's a draw."
            }
            isKingInCheck(state.board, state.turn) -> "Check! ${state.turn.name}'s Turn"
            else -> "${state.turn.name}'s Turn"
        }
        
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (isGameOver) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = statusText,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = if (isGameOver) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }

        // Board
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            ) {
                if (appState.boardTheme == BoardTheme.CUSTOM && appState.customImageUri.isNotEmpty()) {
                    AsyncImage(
                        model = appState.customImageUri,
                        contentDescription = "Custom Board Background",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = false
                ) {
                    items(64) { index ->
                        val row = index / 8
                        val col = index % 8
                        val pos = Position(row, col)
                        val isLightSquare = (row + col) % 2 == 0
                        
                        val piece = state.board[pos]
                        val isSelected = state.selectedPos == pos
                        val isValidMove = state.validMoves.contains(pos)

                        val cellColor = when {
                            isSelected -> Color(0x88F6E05E)
                            appState.boardTheme == BoardTheme.CUSTOM && appState.customImageUri.isNotEmpty() -> 
                                if (isLightSquare) Color(0x33FFFFFF) else Color(0x33000000)
                            isLightSquare -> appState.boardTheme.lightColor
                            else -> appState.boardTheme.darkColor
                        }

                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(cellColor)
                                .clickable { viewModel.onSquareClicked(pos) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isValidMove) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x8848BB78))
                                )
                            }

                            if (piece != null) {
                                Text(
                                    text = piece.type.symbol,
                                    fontSize = 32.sp,
                                    textAlign = TextAlign.Center,
                                    color = if (piece.color == PieceColor.WHITE) Color.White else Color.Black,
                                    style = androidx.compose.ui.text.TextStyle(
                                        shadow = androidx.compose.ui.graphics.Shadow(
                                            color = if (piece.color == PieceColor.WHITE) Color.Black else Color.White,
                                            blurRadius = 4f
                                        )
                                    ),
                                    modifier = Modifier.offset(y = (-2).dp) // visual centering tweak
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = onBackToMenu) {
                Text("Menu")
            }
            TextButton(
                onClick = { viewModel.undoMove() },
                enabled = state.history.isNotEmpty()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Undo")
                Spacer(modifier = Modifier.width(4.dp))
                Text("Undo")
            }
            Button(onClick = { viewModel.resetGame() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Restart")
                Spacer(modifier = Modifier.width(4.dp))
                Text("Restart")
            }
        }
    }
}
