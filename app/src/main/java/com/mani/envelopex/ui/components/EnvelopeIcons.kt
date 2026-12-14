package com.mani.envelopex.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsCricket
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class EnvelopeIconOption(val key: String, val icon: ImageVector)

val EnvelopeIconChoices: List<EnvelopeIconOption> = listOf(
    EnvelopeIconOption("restaurant", Icons.Rounded.Restaurant),
    EnvelopeIconOption("flight", Icons.Rounded.Flight),
    EnvelopeIconOption("medical_services", Icons.Rounded.MedicalServices),
    EnvelopeIconOption("sports_esports", Icons.Rounded.SportsEsports),
    EnvelopeIconOption("home", Icons.Rounded.Home),
    EnvelopeIconOption("savings", Icons.Rounded.Savings),
    EnvelopeIconOption("category", Icons.Rounded.Category),
    EnvelopeIconOption("shopping_bag", Icons.Rounded.ShoppingBag),
    EnvelopeIconOption("school", Icons.Rounded.School),
    EnvelopeIconOption("fitness_center", Icons.Rounded.FitnessCenter),
    EnvelopeIconOption("pets", Icons.Rounded.Pets),
    EnvelopeIconOption("phone", Icons.Rounded.Phone),
    EnvelopeIconOption("directions_bus", Icons.Rounded.DirectionsBus),
    EnvelopeIconOption("local_cafe", Icons.Rounded.LocalCafe),
    EnvelopeIconOption("card_giftcard", Icons.Rounded.CardGiftcard),
    EnvelopeIconOption("work", Icons.Rounded.Work),
    EnvelopeIconOption("child_care", Icons.Rounded.ChildCare),
    EnvelopeIconOption("build", Icons.Rounded.Build),
    EnvelopeIconOption("movie", Icons.Rounded.Movie),
    EnvelopeIconOption("local_pharmacy", Icons.Rounded.LocalPharmacy),
    EnvelopeIconOption("sports_cricket", Icons.Rounded.SportsCricket),
    EnvelopeIconOption("music_note", Icons.Rounded.MusicNote),
    EnvelopeIconOption("wifi", Icons.Rounded.Wifi),
    EnvelopeIconOption("water_drop", Icons.Rounded.WaterDrop),
    EnvelopeIconOption("bolt", Icons.Rounded.Bolt),
)

fun envelopeIcon(key: String): ImageVector =
    EnvelopeIconChoices.firstOrNull { it.key == key }?.icon ?: Icons.Rounded.Category
