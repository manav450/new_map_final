package com.roboexpo.navigator.ui

import com.roboexpo.navigator.data.csv.VenueCsvParser
import com.roboexpo.navigator.data.model.VenueGraph
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationGroupingTest {
    @Test
    fun groupsManualStartLocationsByVenueArea() {
        val graph = loadVenueGraph()

        assertEquals(StartGroup.ENTRANCES, graph.nodes.getValue("E01").startGroup(graph))
        assertEquals(StartGroup.HOME_ZONE, graph.nodes.getValue("R30").startGroup(graph))
        assertEquals(StartGroup.HOSPITAL, graph.nodes.getValue("R31").startGroup(graph))
        assertEquals(StartGroup.STALLS, graph.nodes.getValue("R05").startGroup(graph))
        assertEquals(StartGroup.PAPER_PRESENTATION, graph.nodes.getValue("R16").startGroup(graph))
        assertEquals(StartGroup.SAR, graph.nodes.getValue("R13").startGroup(graph))
    }

    @Test
    fun filtersDestinationsBySemanticCategory() {
        val graph = loadVenueGraph()

        assertEquals(DestinationCategory.EXITS, graph.nodes.getValue("E02").destinationCategory(graph))
        assertEquals(DestinationCategory.HOME_ZONE, graph.nodes.getValue("R01").destinationCategory(graph))
        assertEquals(DestinationCategory.HOSPITAL, graph.nodes.getValue("R20").destinationCategory(graph))
        assertEquals(DestinationCategory.STALLS, graph.nodes.getValue("R05").destinationCategory(graph))
        assertEquals(DestinationCategory.DEMOS, graph.nodes.getValue("R16").destinationCategory(graph))
    }

    private fun loadVenueGraph(): VenueGraph {
        val nodes = resource(NODES_RESOURCE).use { VenueCsvParser.parseNodes(it.reader().readText()) }
        val edges = resource(EDGES_RESOURCE).use { VenueCsvParser.parseEdges(it.reader().readText()) }
        return VenueGraph.create(nodes, edges)
    }

    private fun resource(name: String) =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) { "Missing test resource '$name'." }

    private companion object {
        const val NODES_RESOURCE = "nodes.csv"
        const val EDGES_RESOURCE = "edges.csv"
    }
}
