package com.crownloop.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crownloop.ui.CrownloopApp
import com.crownloop.ui.GameController

/** Keeps the game alive across screen rotations. */
class GameViewModel : ViewModel() {
    val controller = GameController(viewModelScope)
}

class MainActivity : ComponentActivity() {
    private val vm: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { CrownloopApp(vm.controller) }
    }
}
