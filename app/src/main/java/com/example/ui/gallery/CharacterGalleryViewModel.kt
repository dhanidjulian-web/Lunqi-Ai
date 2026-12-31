package com.example.ui.gallery

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CustomAvatarVault
import com.example.data.local.CustomGalleryPhoto
import com.example.data.local.DefaultGalleryPhoto
import com.example.data.model.Persona
import com.example.data.repository.CompanionRepository
import com.example.ui.components.CharacterEmotionalPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class GalleryFilter(val label: String) {
    ALL("Semua"),
    DEFAULT_PHOTOS("Foto Default"),
    CUSTOM_PHOTOS("Foto Kustom"),
    ANIMATED_STATES("State Animasi")
}

sealed interface GalleryPhotoSelection {
    data class DefaultPhoto(val item: DefaultGalleryPhoto) : GalleryPhotoSelection
    data class CustomPhoto(val item: CustomGalleryPhoto) : GalleryPhotoSelection
}

class CharacterGalleryViewModel(
    private val appContext: Context,
    private val repository: CompanionRepository
) : ViewModel() {

    companion object {
        private const val TAG = "CharacterGalleryVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val defaultPhotos: List<DefaultGalleryPhoto> = CustomAvatarVault.defaultAvatarItems()

    private val _customPhotos = MutableStateFlow<List<CustomGalleryPhoto>>(emptyList())
    val customPhotos: StateFlow<List<CustomGalleryPhoto>> = _customPhotos.asStateFlow()

    private val _isLoadingCustom = MutableStateFlow(true)
    val isLoadingCustom: StateFlow<Boolean> = _isLoadingCustom.asStateFlow()

    private val _selectedFilter = MutableStateFlow(GalleryFilter.ALL)
    val selectedFilter: StateFlow<GalleryFilter> = _selectedFilter.asStateFlow()

    private val _selectedEmotionalPreset = MutableStateFlow(CharacterEmotionalPreset.AFFECTIONATE)
    val selectedEmotionalPreset: StateFlow<CharacterEmotionalPreset> = _selectedEmotionalPreset.asStateFlow()

    private val _selectedPreviewPhoto = MutableStateFlow<GalleryPhotoSelection?>(
        defaultPhotos.firstOrNull()?.let { GalleryPhotoSelection.DefaultPhoto(it) }
    )
    val selectedPreviewPhoto: StateFlow<GalleryPhotoSelection?> = _selectedPreviewPhoto.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isWorking = MutableStateFlow(false)
    val isWorking: StateFlow<Boolean> = _isWorking.asStateFlow()

    val personas: StateFlow<List<Persona>> = repository.observePersonas()
        .catch { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Error observing personas for gallery", err)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    init {
        refreshCustomPhotos()
    }

    fun selectFilter(filter: GalleryFilter) {
        _selectedFilter.value = filter
    }

    fun selectEmotionalPreset(preset: CharacterEmotionalPreset) {
        _selectedEmotionalPreset.value = preset
    }

    fun selectPreviewPhoto(selection: GalleryPhotoSelection) {
        _selectedPreviewPhoto.value = selection
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun refreshCustomPhotos() {
        viewModelScope.launch {
            _isLoadingCustom.value = true
            try {
                _customPhotos.value = CustomAvatarVault.listCustomPhotos(appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed listing custom photos", e)
                _actionMessage.value = "Gagal memuat foto kustom: ${e.localizedMessage}"
            } finally {
                _isLoadingCustom.value = false
            }
        }
    }

    fun importCustomPhoto(uri: Uri) {
        viewModelScope.launch {
            _isWorking.value = true
            try {
                val res = CustomAvatarVault.importPhotoFromUri(appContext, uri)
                res.onSuccess { photo ->
                    val updated = CustomAvatarVault.listCustomPhotos(appContext)
                    _customPhotos.value = updated
                    _selectedPreviewPhoto.value = GalleryPhotoSelection.CustomPhoto(photo)
                    _actionMessage.value = "Foto berhasil ditambahkan ke galeri!"
                }.onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal mengimpor foto."
                }
            } finally {
                _isWorking.value = false
            }
        }
    }

    fun deleteCustomPhoto(photo: CustomGalleryPhoto) {
        viewModelScope.launch {
            _isWorking.value = true
            try {
                val deleteRes = CustomAvatarVault.deleteCustomPhoto(appContext, photo.filePath)
                deleteRes.onSuccess {
                    // Detach from any persona currently referencing the deleted local photo
                    personas.value
                        .filter { it.localAvatarPath == photo.filePath }
                        .forEach { persona ->
                            repository.savePersona(
                                persona.copy(
                                    avatarKey = if (persona.avatarKey == "custom") "luna" else persona.avatarKey,
                                    localAvatarPath = null
                                )
                            )
                        }
                    val updated = CustomAvatarVault.listCustomPhotos(appContext)
                    _customPhotos.value = updated
                    val currentPreview = _selectedPreviewPhoto.value
                    if (currentPreview is GalleryPhotoSelection.CustomPhoto && currentPreview.item.filePath == photo.filePath) {
                        _selectedPreviewPhoto.value = defaultPhotos.firstOrNull()?.let {
                            GalleryPhotoSelection.DefaultPhoto(it)
                        }
                    }
                    _actionMessage.value = "Foto kustom berhasil dihapus."
                }.onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal menghapus foto."
                }
            } finally {
                _isWorking.value = false
            }
        }
    }

    fun assignDefaultPhotoToPersona(persona: Persona, avatarKey: String) {
        viewModelScope.launch {
            _isWorking.value = true
            try {
                val res = repository.savePersona(
                    persona.copy(
                        avatarKey = avatarKey,
                        localAvatarPath = null
                    )
                )
                res.onSuccess {
                    _actionMessage.value = "Foto ${persona.name} diperbarui ke $avatarKey."
                }.onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal memperbarui foto persona."
                }
            } finally {
                _isWorking.value = false
            }
        }
    }

    fun assignCustomPhotoToPersona(persona: Persona, photoPath: String) {
        viewModelScope.launch {
            _isWorking.value = true
            try {
                val res = repository.savePersona(
                    persona.copy(
                        avatarKey = "custom",
                        localAvatarPath = photoPath
                    )
                )
                res.onSuccess {
                    _actionMessage.value = "Foto kustom diterapkan ke ${persona.name}."
                }.onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal menerapkan foto kustom."
                }
            } finally {
                _isWorking.value = false
            }
        }
    }
}
