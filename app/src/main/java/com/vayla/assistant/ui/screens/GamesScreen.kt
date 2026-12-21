package com.vayla.assistant.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vayla.assistant.data.GameScores
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

private enum class GameTab(val title: String) {
    TIC_TAC_TOE("Tic-Tac-Toe"),
    SNAKE("Snake"),
    BLOCK_PUZZLE("Blocks"),
    CAR_RACING("Racer")
}

@Composable
fun GamesScreen(
    scores: GameScores,
    onTicTacToeWin: () -> Unit,
    onSnakeScore: (Int) -> Unit,
    onBlockPuzzleScore: (Int) -> Unit,
    onRacingScore: (Int) -> Unit
) {
    var selectedTab by remember { mutableStateOf(GameTab.TIC_TAC_TOE) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Offline Arcade",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "100% offline playable · No internet or AI key needed",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GameTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.title, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            when (selectedTab) {
                GameTab.TIC_TAC_TOE -> TicTacToeGame(
                    totalWins = scores.ticTacToeWins,
                    onWin = onTicTacToeWin
                )

                GameTab.SNAKE -> SnakeGame(
                    bestScore = scores.snakeBest,
                    onScoreUpdate = onSnakeScore
                )

                GameTab.BLOCK_PUZZLE -> BlockPuzzleGame(
                    bestScore = scores.blockPuzzleBest,
                    onScoreUpdate = onBlockPuzzleScore
                )

                GameTab.CAR_RACING -> CarRacingGame(
                    bestScore = scores.racingBest,
                    onScoreUpdate = onRacingScore
                )
            }
        }
    }
}

@Composable
private fun TicTacToeGame(totalWins: Int, onWin: () -> Unit) {
    var board by remember { mutableStateOf(List(9) { "" }) }
    var currentPlayer by remember { mutableStateOf("X") }
    var vsAi by remember { mutableStateOf(true) }
    var winner by remember { mutableStateOf<String?>(null) }

    fun checkWinner(b: List<String>): String? {
        val lines = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
            listOf(0, 4, 8), listOf(2, 4, 6)
        )
        for (line in lines) {
            val a = b[line[0]]
            if (a.isNotEmpty() && a == b[line[1]] && a == b[line[2]]) return a
        }
        return if (b.none { it.isEmpty() }) "DRAW" else null
    }

    fun pickAiMove(b: List<String>): Int {
        val empty = b.indices.filter { b[it].isEmpty() }
        // Try winning move
        for (idx in empty) {
            val copy = b.toMutableList().apply { this[idx] = "O" }
            if (checkWinner(copy) == "O") return idx
        }
        // Block player win
        for (idx in empty) {
            val copy = b.toMutableList().apply { this[idx] = "X" }
            if (checkWinner(copy) == "X") return idx
        }
        if (4 in empty) return 4
        return empty.random()
    }

    LaunchedEffect(board, currentPlayer, vsAi, winner) {
        if (vsAi && currentPlayer == "O" && winner == null) {
            delay(320)
            val empty = board.indices.filter { board[it].isEmpty() }
            if (empty.isNotEmpty()) {
                val move = pickAiMove(board)
                val next = board.toMutableList().apply { this[move] = "O" }
                board = next
                val w = checkWinner(next)
                if (w != null) winner = w else currentPlayer = "X"
            }
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Wins: $totalWins", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = vsAi, onClick = {
                        vsAi = true; board = List(9) { "" }; currentPlayer = "X"; winner = null
                    }, label = { Text("vs AI") })
                    FilterChip(selected = !vsAi, onClick = {
                        vsAi = false; board = List(9) { "" }; currentPlayer = "X"; winner = null
                    }, label = { Text("2P") })
                }
            }

            Text(
                text = when (winner) {
                    "X" -> "Player X Wins!"
                    "O" -> if (vsAi) "VAYLA Bot Wins!" else "Player O Wins!"
                    "DRAW" -> "Draw Match!"
                    else -> "Turn: $currentPlayer"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0..2) {
                            val idx = r * 3 + c
                            val mark = board[idx]
                            Button(
                                onClick = {
                                    if (winner == null && mark.isEmpty() && (!vsAi || currentPlayer == "X")) {
                                        val next = board.toMutableList().apply { this[idx] = currentPlayer }
                                        board = next
                                        val w = checkWinner(next)
                                        if (w != null) {
                                            winner = w
                                            if (w == "X") onWin()
                                        } else {
                                            currentPlayer = if (currentPlayer == "X") "O" else "X"
                                        }
                                    }
                                },
                                modifier = Modifier.size(86.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(
                                    text = mark,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { board = List(9) { "" }; currentPlayer = "X"; winner = null },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Restart Match")
            }
        }
    }
}

@Composable
private fun SnakeGame(bestScore: Int, onScoreUpdate: (Int) -> Unit) {
    val gridSize = 16
    var snake by remember { mutableStateOf(listOf(8 to 8, 7 to 8, 6 to 8)) }
    var dir by remember { mutableStateOf(1 to 0) }
    var food by remember { mutableStateOf(12 to 8) }
    var score by remember { mutableIntStateOf(0) }
    var gameOver by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(true) }

    fun reset() {
        snake = listOf(8 to 8, 7 to 8, 6 to 8)
        dir = 1 to 0
        food = 12 to 8
        score = 0
        gameOver = false
        running = true
    }

    LaunchedEffect(running, gameOver) {
        while (running && !gameOver) {
            delay(150)
            val head = snake.first()
            val nextHead = (head.first + dir.first) to (head.second + dir.second)
            if (nextHead.first !in 0 until gridSize ||
                nextHead.second !in 0 until gridSize ||
                nextHead in snake
            ) {
                gameOver = true
                onScoreUpdate(score)
            } else {
                val ate = nextHead == food
                val grown = listOf(nextHead) + if (ate) snake else snake.dropLast(1)
                snake = grown
                if (ate) {
                    score += 10
                    onScoreUpdate(score)
                    val free = buildList {
                        for (x in 0 until gridSize) for (y in 0 until gridSize) {
                            if ((x to y) !in grown) add(x to y)
                        }
                    }
                    if (free.isNotEmpty()) food = free.random()
                }
            }
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Score: $score", fontWeight = FontWeight.Bold)
                Text("Best: ${maxOf(score, bestScore)}", color = MaterialTheme.colorScheme.primary)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF040914))
                    .pointerInput(Unit) {
                        detectDragGestures { _, drag ->
                            if (abs(drag.x) > abs(drag.y)) {
                                if (drag.x > 16 && dir.first != -1) dir = 1 to 0
                                else if (drag.x < -16 && dir.first != 1) dir = -1 to 0
                            } else {
                                if (drag.y > 16 && dir.second != -1) dir = 0 to 1
                                else if (drag.y < -16 && dir.second != 1) dir = 0 to -1
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cell = size.width / gridSize
                    drawRoundRect(
                        color = Color(0xFF34D399),
                        topLeft = Offset(food.first * cell + 2f, food.second * cell + 2f),
                        size = Size(cell - 4f, cell - 4f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    snake.forEachIndexed { idx, seg ->
                        drawRoundRect(
                            color = if (idx == 0) Color(0xFF00E5FF) else Color(0xFF0284C7),
                            topLeft = Offset(seg.first * cell + 1.5f, seg.second * cell + 1.5f),
                            size = Size(cell - 3f, cell - 3f),
                            cornerRadius = CornerRadius(5f, 5f)
                        )
                    }
                }
                if (gameOver) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xBB050A14)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Game Over", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            Text("Score: $score", color = Color(0xFF00E5FF))
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { reset() }) { Text("Play Again") }
                        }
                    }
                }
            }

            // Touch D-Pad
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { if (dir.second != 1) dir = 0 to -1 }) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Up")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { if (dir.first != 1) dir = -1 to 0 }) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Left")
                    }
                    OutlinedButton(onClick = { reset() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Restart")
                    }
                    Button(onClick = { if (dir.first != -1) dir = 1 to 0 }) {
                        Icon(Icons.Rounded.ArrowForward, contentDescription = "Right")
                    }
                }
                Button(onClick = { if (dir.second != -1) dir = 0 to 1 }) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Down")
                }
            }
        }
    }
}

@Composable
private fun BlockPuzzleGame(bestScore: Int, onScoreUpdate: (Int) -> Unit) {
    val cols = 10
    val rows = 16
    val shapes = remember {
        listOf(
            listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0),
            listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1),
            listOf(1 to 0, 0 to 1, 1 to 1, 2 to 1),
            listOf(0 to 0, 0 to 1, 1 to 1, 2 to 1),
            listOf(2 to 0, 0 to 1, 1 to 1, 2 to 1),
            listOf(1 to 0, 2 to 0, 0 to 1, 1 to 1),
            listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1)
        )
    }
    val palette = remember {
        listOf(
            Color(0xFF00E5FF), Color(0xFFFACC15), Color(0xFFA855F7),
            Color(0xFF3B82F6), Color(0xFFF97316), Color(0xFF22C55E), Color(0xFFEF4444)
        )
    }

    var grid by remember { mutableStateOf(List(rows) { MutableList(cols) { -1 }.toList() }) }
    var pieceIdx by remember { mutableIntStateOf(Random.nextInt(shapes.size)) }
    var pieceCells by remember { mutableStateOf(shapes[pieceIdx]) }
    var px by remember { mutableIntStateOf(3) }
    var py by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var gameOver by remember { mutableStateOf(false) }

    fun canPlace(cells: List<Pair<Int, Int>>, nx: Int, ny: Int, g: List<List<Int>>): Boolean {
        return cells.all { (cx, cy) ->
            val x = nx + cx
            val y = ny + cy
            x in 0 until cols && y in 0 until rows && g[y][x] == -1
        }
    }

    fun lockAndClear() {
        val next = grid.map { it.toMutableList() }.toMutableList()
        pieceCells.forEach { (cx, cy) ->
            val x = px + cx
            val y = py + cy
            if (y in 0 until rows && x in 0 until cols) {
                next[y][x] = pieceIdx
            }
        }
        val remaining = next.filter { row -> row.any { it == -1 } }.toMutableList()
        val cleared = rows - remaining.size
        repeat(cleared) { remaining.add(0, MutableList(cols) { -1 }) }
        grid = remaining
        if (cleared > 0) {
            score += cleared * 100
            onScoreUpdate(score)
        }
        val nextIdx = Random.nextInt(shapes.size)
        val nextCells = shapes[nextIdx]
        if (!canPlace(nextCells, 3, 0, remaining)) {
            gameOver = true
            onScoreUpdate(score)
        } else {
            pieceIdx = nextIdx
            pieceCells = nextCells
            px = 3
            py = 0
        }
    }

    fun rotatePiece() {
        val rotated = pieceCells.map { (cx, cy) -> (2 - cy) to cx }
        val minX = rotated.minOf { it.first }
        val minY = rotated.minOf { it.second }
        val norm = rotated.map { (it.first - minX) to (it.second - minY) }
        if (canPlace(norm, px, py, grid)) pieceCells = norm
    }

    fun reset() {
        grid = List(rows) { List(cols) { -1 } }
        pieceIdx = Random.nextInt(shapes.size)
        pieceCells = shapes[pieceIdx]
        px = 3
        py = 0
        score = 0
        gameOver = false
    }

    LaunchedEffect(gameOver) {
        while (!gameOver) {
            delay(460)
            if (canPlace(pieceCells, px, py + 1, grid)) {
                py += 1
            } else {
                lockAndClear()
            }
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Score: $score", fontWeight = FontWeight.Bold)
                Text("Best: ${maxOf(score, bestScore)}", color = MaterialTheme.colorScheme.primary)
            }

            Box(
                modifier = Modifier
                    .width(230.dp)
                    .height(360.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF040914))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cw = size.width / cols
                    val ch = size.height / rows
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val cellColor = grid[r][c]
                            if (cellColor >= 0) {
                                drawRoundRect(
                                    color = palette[cellColor % palette.size],
                                    topLeft = Offset(c * cw + 1f, r * ch + 1f),
                                    size = Size(cw - 2f, ch - 2f),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }
                    }
                    pieceCells.forEach { (cx, cy) ->
                        drawRoundRect(
                            color = palette[pieceIdx % palette.size],
                            topLeft = Offset((px + cx) * cw + 1f, (py + cy) * ch + 1f),
                            size = Size(cw - 2f, ch - 2f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
                if (gameOver) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xBB050A14)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Game Over", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            Text("Score: $score", color = Color(0xFF00E5FF))
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { reset() }) { Text("Restart") }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(onClick = { if (!gameOver && canPlace(pieceCells, px - 1, py, grid)) px -= 1 }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Left")
                }
                Button(onClick = { if (!gameOver) rotatePiece() }) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate")
                }
                Button(onClick = {
                    if (!gameOver) {
                        while (canPlace(pieceCells, px, py + 1, grid)) py += 1
                        lockAndClear()
                    }
                }) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Drop")
                }
                Button(onClick = { if (!gameOver && canPlace(pieceCells, px + 1, py, grid)) px += 1 }) {
                    Icon(Icons.Rounded.ArrowForward, contentDescription = "Right")
                }
            }
            OutlinedButton(onClick = { reset() }, modifier = Modifier.fillMaxWidth()) {
                Text("Restart Block Puzzle")
            }
        }
    }
}

private data class TrafficCar(val lane: Int, val y: Float)

@Composable
private fun CarRacingGame(bestScore: Int, onScoreUpdate: (Int) -> Unit) {
    var playerLane by remember { mutableIntStateOf(1) }
    var traffic by remember { mutableStateOf(listOf(TrafficCar(0, 0.1f), TrafficCar(2, -0.4f))) }
    var roadPhase by remember { mutableStateOf(0f) }
    var score by remember { mutableIntStateOf(0) }
    var gameOver by remember { mutableStateOf(false) }

    fun reset() {
        playerLane = 1
        traffic = listOf(TrafficCar(0, 0.05f), TrafficCar(2, -0.45f))
        score = 0
        gameOver = false
    }

    LaunchedEffect(gameOver) {
        while (!gameOver) {
            delay(32)
            roadPhase = (roadPhase + 0.04f) % 1f
            val speed = 0.015f + (score / 1200f).coerceAtMost(0.025f)
            val moved = traffic.map { it.copy(y = it.y + speed) }.map { car ->
                if (car.y > 1.1f) {
                    score += 10
                    onScoreUpdate(score)
                    TrafficCar(lane = Random.nextInt(3), y = -0.25f)
                } else car
            }
            traffic = moved
            val crash = moved.any { it.lane == playerLane && it.y in 0.72f..0.92f }
            if (crash) {
                gameOver = true
                onScoreUpdate(score)
            }
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Distance: $score m", fontWeight = FontWeight.Bold)
                Text("Best: ${maxOf(score, bestScore)} m", color = MaterialTheme.colorScheme.primary)
            }

            Box(
                modifier = Modifier
                    .width(240.dp)
                    .height(340.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0A1120))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val laneW = size.width / 3f
                    // Lane lines
                    for (lane in 1..2) {
                        val lx = lane * laneW
                        for (dash in -1..6) {
                            val dy = ((dash + roadPhase) / 6f) * size.height
                            drawLine(
                                color = Color(0xFF334155),
                                start = Offset(lx, dy),
                                end = Offset(lx, dy + 28f),
                                strokeWidth = 4f
                            )
                        }
                    }

                    // Oncoming traffic
                    traffic.forEach { car ->
                        val cx = car.lane * laneW + laneW * 0.2f
                        val cy = car.y * size.height
                        drawRoundRect(
                            color = Color(0xFFF43F5E),
                            topLeft = Offset(cx, cy),
                            size = Size(laneW * 0.6f, size.height * 0.14f),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                    }

                    // Player car
                    val px = playerLane * laneW + laneW * 0.2f
                    val py = size.height * 0.78f
                    drawRoundRect(
                        color = Color(0xFF00E5FF),
                        topLeft = Offset(px, py),
                        size = Size(laneW * 0.6f, size.height * 0.15f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                }

                if (gameOver) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xBB050A14)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Crash!", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            Text("Score: $score m", color = Color(0xFF00E5FF))
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = { reset() }) { Text("Race Again") }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { if (!gameOver && playerLane > 0) playerLane -= 1 },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Steer Left")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Left")
                }
                Button(
                    onClick = { if (!gameOver && playerLane < 2) playerLane += 1 },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Right")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.Rounded.ArrowForward, contentDescription = "Steer Right")
                }
            }
            OutlinedButton(onClick = { reset() }, modifier = Modifier.fillMaxWidth()) {
                Text("Restart Race")
            }
        }
    }
}
