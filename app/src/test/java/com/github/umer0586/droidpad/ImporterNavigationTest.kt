package com.github.umer0586.droidpad

import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import com.github.umer0586.droidpad.data.ExternalData
import com.github.umer0586.droidpad.data.database.entities.ConnectionConfig
import com.github.umer0586.droidpad.data.database.entities.ConnectionType
import com.github.umer0586.droidpad.data.database.entities.ControlPad
import com.github.umer0586.droidpad.data.database.entities.ControlPadItem
import com.github.umer0586.droidpad.data.database.entities.ItemType
import com.github.umer0586.droidpad.data.database.entities.Orientation
import com.github.umer0586.droidpad.ui.screens.CustomNavType
import com.github.umer0586.droidpad.ui.screens.Route
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.reflect.typeOf

@RunWith(RobolectricTestRunner::class)
class ImporterNavigationTest {
    @Test
    fun preservesLiteralPercentSignsInImportedPadAndGauge() {
        val nav = NavHostController(RuntimeEnvironment.getApplication())
        nav.navigatorProvider.addNavigator(ComposeNavigator())
        nav.graph = nav.createGraph(startDestination = Route.JsonImporterScreen) {
            composable<Route.JsonImporterScreen> {}
            composable<Route.ImporterScreen>(
                typeMap = mapOf(typeOf<ExternalData>() to CustomNavType.ExternalDataType)
            ) {}
            composable<Route.ControlPadPlayScreen>(
                typeMap = mapOf(typeOf<ControlPad>() to CustomNavType.ControlPadType)
            ) {}
        }
        val pad = ControlPad(name = "Room %20", orientation = Orientation.PORTRAIT)
        val gauge = ControlPadItem(
            itemIdentifier = "humidity",
            controlPadId = 1,
            itemType = ItemType.GAUGE,
            properties = """{"unit":"%"}"""
        )
        val data = ExternalData(pad, listOf(gauge), ConnectionConfig(1, 1, ConnectionType.MQTT_V3, "{}"))
        nav.navigate(Route.ImporterScreen(data))
        val imported = requireNotNull(nav.currentBackStackEntry).toRoute<Route.ImporterScreen>()
        assertEquals(data.toJson(), imported.externalData.toJson())

        nav.navigate(Route.ControlPadPlayScreen(pad))
        assertEquals(pad, requireNotNull(nav.currentBackStackEntry).toRoute<Route.ControlPadPlayScreen>().controlPad)
    }
}
