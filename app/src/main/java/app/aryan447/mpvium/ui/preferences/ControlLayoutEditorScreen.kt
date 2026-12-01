package app.aryan447.mpvium.ui.preferences

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aryan447.mpvium.preferences.AdvancedPreferences
import app.aryan447.mpvium.preferences.AppearancePreferences
import app.aryan447.mpvium.preferences.CustomScriptButton
import app.aryan447.mpvium.preferences.LayoutControlItem
import app.aryan447.mpvium.preferences.PlayerButton
import app.aryan447.mpvium.preferences.allPlayerButtons
import app.aryan447.mpvium.preferences.preference.Preference
import app.aryan447.mpvium.preferences.preference.collectAsState
import app.aryan447.mpvium.presentation.Screen
import app.aryan447.mpvium.presentation.components.ConfirmDialog
import app.aryan447.mpvium.ui.player.controls.components.CustomButtonIcon
import app.aryan447.mpvium.ui.player.controls.components.CustomButtonIconRegistry
import app.aryan447.mpvium.ui.preferences.components.CustomButtonChip
import app.aryan447.mpvium.ui.preferences.components.PlayerButtonChip
import kotlinx.serialization.Serializable
import me.zhanghai.compose.preference.PreferenceCategory
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

@Serializable
data class ControlLayoutEditorScreen(
  val region: ControlRegion,
) : Screen {
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
  @Composable
  override fun Content() {
    val preferences = koinInject<AppearancePreferences>()
    val advancedPreferences = koinInject<AdvancedPreferences>()
    val rawCustomButtons by advancedPreferences.customScriptButtons.collectAsState()
    val customButtons = remember(rawCustomButtons) { CustomScriptButton.decode(rawCustomButtons) }
    val customButtonById = remember(customButtons) { customButtons.associateBy { it.id } }

    // Get all 4 preferences as a List
    val prefs =
      remember(region) {
        when (region) {
          ControlRegion.TOP_RIGHT ->
            listOf(
              preferences.topRightControls,
              preferences.topLeftControls,
              preferences.bottomRightControls,
              preferences.bottomLeftControls,
            )
          ControlRegion.BOTTOM_RIGHT ->
            listOf(
              preferences.bottomRightControls,
              preferences.topLeftControls,
              preferences.topRightControls,
              preferences.bottomLeftControls,
            )
          ControlRegion.BOTTOM_LEFT ->
            listOf(
              preferences.bottomLeftControls,
              preferences.topLeftControls,
              preferences.topRightControls,
              preferences.bottomRightControls,
            )
          ControlRegion.PORTRAIT_BOTTOM ->
            listOf(
              preferences.portraitBottomControls,
            )
          ControlRegion.MODERN_ACTIONS ->
            listOf(
              preferences.modernActionControls,
            )
          ControlRegion.MODERN_TOP_LEFT ->
            listOf(
              preferences.modernTopLeftControls,
            )
        }
      }

    val prefToEdit: Preference<String> = prefs[0]

    // State for buttons used in *other* regions
    val disabledTokens by remember {
      mutableStateOf(
        if (region == ControlRegion.PORTRAIT_BOTTOM || region == ControlRegion.MODERN_ACTIONS || region == ControlRegion.MODERN_TOP_LEFT) {
          emptySet()
        } else {
          val otherPref1: Preference<String> = prefs[1]
          val otherPref2: Preference<String> = prefs[2]
          val otherPref3: Preference<String> = prefs[3]
          (
            preferences.parseLayoutItems(otherPref1.get()) +
              preferences.parseLayoutItems(otherPref2.get()) +
              preferences.parseLayoutItems(otherPref3.get())
          ).map { it.token }.toSet()
        },
      )
    }

    var selectedItems by remember(customButtonById) {
      mutableStateOf(
        preferences.parseLayoutItems(prefToEdit.get()).filter { item ->
          item !is LayoutControlItem.Custom || item.id in customButtonById
        },
      )
    }

    DisposableEffect(Unit) {
      onDispose {
        prefToEdit.set(selectedItems.joinToString(",") { it.token })
      }
    }

    val title =
      remember(region) {
        when (region) {
          ControlRegion.TOP_RIGHT -> "Edit Top Right"
          ControlRegion.BOTTOM_RIGHT -> "Edit Bottom Right"
          ControlRegion.BOTTOM_LEFT -> "Edit Bottom Left"
          ControlRegion.PORTRAIT_BOTTOM -> "Edit Portrait Bottom"
          ControlRegion.MODERN_ACTIONS -> "Edit Action Shortcuts"
          ControlRegion.MODERN_TOP_LEFT -> "Edit Top Left Shortcuts"
        }
      }

    var showResetDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
      ConfirmDialog(
        title = "Reset to default?",
        subtitle = "This will reset the controls in this region to their default configuration.",
        onConfirm = {
          prefToEdit.delete()
          selectedItems = preferences.parseLayoutItems(prefToEdit.get()).filter { item ->
            item !is LayoutControlItem.Custom || item.id in customButtonById
          }
          showResetDialog = false
        },
        onCancel = {
          showResetDialog = false
        },
      )
    }

    Scaffold(
      topBar = {
        SettingsTopBar(
          title = title,
          actions = {
            IconButton(onClick = { showResetDialog = true }) {
              Icon(Icons.Outlined.Restore, contentDescription = "Reset to default")
            }
          },
        )
      },
    ) { padding ->
      ProvidePreferenceLocals {
        val gridState = rememberLazyGridState()
        val reorderableState = rememberReorderableLazyGridState(gridState) { from, to ->
            val fromKey = from.key as? String
            val toKey = to.key as? String

            val fromIndex = selectedItems.indexOfFirst { it.token == fromKey }
            val toIndex = selectedItems.indexOfFirst { it.token == toKey }

            // Only update if indices are valid to prevent unnecessary state changes
            if (fromIndex in selectedItems.indices && toIndex in selectedItems.indices && fromIndex != toIndex) {
                selectedItems = selectedItems.toMutableList().apply {
                    add(toIndex, removeAt(fromIndex))
                }
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 72.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // --- 1. Header & Active Selected Zone ---
            item(span = { GridItemSpan(maxLineSpan) }) {
              androidx.compose.material3.Text(
                      text = "Long press to reorder items. Tap the '-' icon to remove them.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                  )
            }

            // --- 2. Selected Controls (Reorderable) ---
            if (selectedItems.isEmpty()) {
                 item(span = { GridItemSpan(maxLineSpan) }) {
                     androidx.compose.material3.Surface(
                         modifier = Modifier
                             .fillMaxWidth()
                             .height(120.dp),
                          shape = SettingsCardShape,
                          color = MaterialTheme.colorScheme.surfaceContainerLowest,
                          border = BorderStroke(
                              1.dp,
                              MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                          ),
                     ) {
                         androidx.compose.foundation.layout.Column(
                             modifier = Modifier.fillMaxSize(),
                             horizontalAlignment = Alignment.CenterHorizontally,
                             verticalArrangement = Arrangement.Center
                         ) {
                             Icon(
                                 imageVector = Icons.Default.AddCircle,
                                 contentDescription = null,
                                 modifier = Modifier
                                     .size(32.dp)
                                     .padding(bottom = 8.dp),
                                 tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                             )
                             androidx.compose.material3.Text(
                                  text = "Drop zone is empty",
                                  style = MaterialTheme.typography.bodyMedium,
                                  fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                             )
                             androidx.compose.material3.Text(
                                  text = "Tap buttons from the 'Available Palette' below",
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                             )
                         }
                     }
                 }
            } else {
                items(
                    count = selectedItems.size,
                    key = { selectedItems[it].token },
                    span = { index ->
                        val item = selectedItems[index]
                        if (item is LayoutControlItem.Builtin && (item.button == PlayerButton.CURRENT_CHAPTER || item.button == PlayerButton.VIDEO_TITLE)) {
                            GridItemSpan(maxLineSpan)
                        } else {
                            GridItemSpan(1)
                        }
                    }
                ) { index ->
                    val item = selectedItems[index]
                    ReorderableItem(reorderableState, key = item.token) { isDragging ->
                       val elevation by animateFloatAsState(
                           targetValue = if (isDragging) 8f else 0f,
                           label = "drag_elevation"
                       )

                       // Wrap in Box to control alignment/filling within the grid cell
                       androidx.compose.material3.Surface(
                           modifier = Modifier
                               .draggableHandle()
                               .then(
                                   if (item is LayoutControlItem.Builtin && (item.button == PlayerButton.CURRENT_CHAPTER || item.button == PlayerButton.VIDEO_TITLE)) {
                                       Modifier.wrapContentWidth(Alignment.Start)
                                   } else {
                                       Modifier
                                   }
                               ),
                            shape = SettingsTileShape, // Match chip border radius
                           shadowElevation = elevation.dp,
                           color = Color.Transparent
                       ) {
                            when (item) {
                                is LayoutControlItem.Builtin -> {
                                    PlayerButtonChip(
                                        button = item.button,
                                        enabled = true,
                                        onClick = { selectedItems = selectedItems.filterNot { it.token == item.token } },
                                        badgeIcon = Icons.Default.RemoveCircle,
                                        badgeColor = Color(0xFFEF5350),
                                    )
                                }
                                is LayoutControlItem.Custom -> {
                                    val customBtn = customButtonById[item.id]
                                    if (customBtn != null) {
                                        CustomButtonChip(
                                            customButton = customBtn,
                                            enabled = true,
                                            onClick = { selectedItems = selectedItems.filterNot { it.token == item.token } },
                                            badgeIcon = Icons.Default.RemoveCircle,
                                            badgeColor = Color(0xFFEF5350),
                                        )
                                    }
                                }
                            }
                       }
                    }
                }
            }

            // --- 3. SPaceing ---
            item(span = { GridItemSpan(maxLineSpan) }) {
                Spacer(modifier = Modifier.height(40.dp))
            }

            // --- 4. Available Controls  ---
            item(span = { GridItemSpan(maxLineSpan) }) {
                 androidx.compose.material3.Card(
                      modifier = Modifier.fillMaxWidth(),
                      shape = SettingsCardShape,
                      colors = androidx.compose.material3.CardDefaults.cardColors(
                          containerColor = MaterialTheme.colorScheme.surfaceContainer
                      ),
                 ) {
                     FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val selectedTokens = selectedItems.map { it.token }.toSet()
                        val allItems =
                            allPlayerButtons.map { LayoutControlItem.Builtin(it) } +
                                customButtons.map { LayoutControlItem.Custom(it.id) }
                        val availableItems = allItems.filter { it.token !in selectedTokens }
                        availableItems.forEach { item ->
                            val isEnabled = item.token !in disabledTokens
                            when (item) {
                                is LayoutControlItem.Builtin -> {
                                    PlayerButtonChip(
                                        button = item.button,
                                        enabled = isEnabled,
                                        onClick = { selectedItems = selectedItems + item },
                                        badgeIcon = Icons.Default.AddCircle,
                                        badgeColor = if (isEnabled) MaterialTheme.colorScheme.primary
                                                     else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                                    )
                                }
                                is LayoutControlItem.Custom -> {
                                    val customBtn = customButtonById[item.id]
                                    if (customBtn != null) {
                                        CustomButtonChip(
                                            customButton = customBtn,
                                            enabled = isEnabled,
                                            onClick = { selectedItems = selectedItems + item },
                                            badgeIcon = Icons.Default.AddCircle,
                                            badgeColor = if (isEnabled) MaterialTheme.colorScheme.primary
                                                         else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                                        )
                                    }
                                }
                            }
                        }

                        if (availableItems.isEmpty()) {
                            androidx.compose.foundation.layout.Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.material3.Text(
                                    text = "All available buttons are in use.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                 }
            }

            // --- 5. Icons Legend ---
            item(span = { GridItemSpan(maxLineSpan) }) {
                IconsLegend(customButtons = customButtons)
                Spacer(Modifier.height(16.dp))
            }
        }
      }
    }
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// UI Components
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun IconsLegend(
    customButtons: List<CustomScriptButton> = emptyList(),
) {
    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 8.dp),
        shape = SettingsCardShape,
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Text(
                text = "Icons Legend",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // FlowRow grid of icons
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // We use allPlayerButtons to avoid showing NONE and defaults like Back/Title which are static
                allPlayerButtons.forEach { button ->
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.wrapContentWidth()
                    ) {
                        if (button == PlayerButton.AB_LOOP) {
                            // Show Autorenew icon for AB_LOOP
                            Icon(
                                imageVector = button.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            val modifier = if (button == PlayerButton.VERTICAL_FLIP) {
                                Modifier.rotate(90f)
                            } else {
                                Modifier
                            }

                            Icon(
                                imageVector = button.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .then(modifier)
                            )
                        }

                        Text(
                            text = app.aryan447.mpvium.preferences.getPlayerButtonLabel(button),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
                customButtons.forEach { customBtn ->
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.wrapContentWidth()
                    ) {
                        if (CustomButtonIconRegistry.hasIcon(customBtn)) {
                            CustomButtonIcon(
                                iconType = customBtn.iconType,
                                iconValue = customBtn.iconValue,
                                contentDescription = customBtn.title,
                                size = 20.dp,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = customBtn.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
            }
        }
    }
}


