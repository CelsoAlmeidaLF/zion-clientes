package com.systekna.zion.clientes.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val RadiusSm = RoundedCornerShape(6.dp)
val RadiusMd = RoundedCornerShape(8.dp)
val RadiusLg = RoundedCornerShape(10.dp)
val RadiusXl = RoundedCornerShape(16.dp)
val SheetShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

val ZionShapes = Shapes(
    extraSmall = RadiusSm,
    small = RadiusMd,
    medium = RadiusLg,
    large = RadiusXl,
    extraLarge = RadiusXl,
)
