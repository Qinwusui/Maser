package xyz.liusui.maser.n2n.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface UiState
interface UiIntent
interface UiEffect
abstract class MviViewModel<S : UiState, I : UiIntent, E : UiEffect>(initial: S) : ViewModel() {
    private val mutableState = MutableStateFlow(initial)
    private val oneShots = Channel<E>(Channel.BUFFERED)
    val state = mutableState.asStateFlow()
    val effects = oneShots.receiveAsFlow()
    fun dispatch(intent: I) { viewModelScope.launch { handle(intent) } }
    protected abstract suspend fun handle(intent: I)
    protected fun reduce(block: (S) -> S) = mutableState.update(block)
    protected suspend fun emit(effect: E) = oneShots.send(effect)
}
