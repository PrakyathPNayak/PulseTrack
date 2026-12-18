package com.pulsetrack.feature.hydration

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EmojiFoodBeverage
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.pulsetrack.core.model.DrinkType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class VesselIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

object VesselIcons {
    val options: ImmutableList<VesselIconOption> = persistentListOf(
        VesselIconOption(key = "local_drink", label = "Glass", icon = Icons.Outlined.LocalDrink),
        VesselIconOption(key = "water_bottle", label = "Bottle", icon = Icons.Outlined.WaterDrop),
        VesselIconOption(key = "sports_bar", label = "Gym", icon = Icons.Outlined.FitnessCenter),
        VesselIconOption(key = "coffee", label = "Coffee", icon = Icons.Outlined.LocalCafe),
        VesselIconOption(key = "tea", label = "Tea", icon = Icons.Outlined.EmojiFoodBeverage),
        VesselIconOption(key = "bolt", label = "Electrolytes", icon = Icons.Outlined.Bolt),
        VesselIconOption(key = "water_drop", label = "Droplet", icon = Icons.Outlined.Opacity),
        VesselIconOption(key = "wine_bar", label = "Beverage", icon = Icons.Outlined.LocalBar),
    )

    fun resolve(iconKey: String): ImageVector =
        options.firstOrNull { it.key == iconKey }?.icon ?: Icons.Outlined.WaterDrop

    fun resolveForDrinkType(drinkType: DrinkType): ImageVector = when (drinkType) {
        DrinkType.WATER -> Icons.Outlined.WaterDrop
        DrinkType.ELECTROLYTES -> Icons.Outlined.Bolt
        DrinkType.TEA_COFFEE -> Icons.Outlined.LocalCafe
        DrinkType.SUGARY_ALCOHOLIC -> Icons.Outlined.LocalBar
    }
}
