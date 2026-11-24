package com.example.ftmstreadmill.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Two radii: 12 dp for tiles, chips and secondary buttons; 28 dp for sheets and the primary button.
 * Material's five slots map onto those two.
 */
val FtmsShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val PrimaryButtonShape = RoundedCornerShape(28.dp)
val TileShape = RoundedCornerShape(12.dp)
