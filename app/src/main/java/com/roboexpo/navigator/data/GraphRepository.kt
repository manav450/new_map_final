package com.roboexpo.navigator.data

import android.content.Context
import com.roboexpo.navigator.data.csv.CsvFormatException
import com.roboexpo.navigator.data.csv.VenueCsvParser
import com.roboexpo.navigator.data.model.GraphValidationException
import com.roboexpo.navigator.data.model.VenueGraph
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Loads and validates the venue graph from packaged application assets. */
@Singleton
class GraphRepository private constructor(
    private val loader: () -> VenueGraph,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(loader = { loadFromAssets(context) })

    /** Loads nodes.csv and edges.csv, validates them, and computes all edge weights. */
    fun loadGraph(): VenueGraph = loader()

    companion object {
        private const val NODES_FILE = "nodes.csv"
        private const val EDGES_FILE = "edges.csv"

        fun fromLoader(loader: () -> VenueGraph): GraphRepository = GraphRepository(loader)

        private fun loadFromAssets(context: Context): VenueGraph {
            try {
                val nodes = context.assets.open(NODES_FILE).bufferedReader().use {
                    VenueCsvParser.parseNodes(it.readText())
                }
                val edges = context.assets.open(EDGES_FILE).bufferedReader().use {
                    VenueCsvParser.parseEdges(it.readText())
                }
                return VenueGraph.create(nodes, edges)
            } catch (error: IOException) {
                throw VenueDataException(
                    "Could not read $NODES_FILE or $EDGES_FILE from app/src/main/assets. " +
                        "Add the venue CSV files before launching navigation.",
                    error,
                )
            } catch (error: CsvFormatException) {
                throw VenueDataException(error.message ?: "Venue CSV format is invalid.", error)
            } catch (error: GraphValidationException) {
                throw VenueDataException(error.message ?: "Venue graph validation failed.", error)
            }
        }
    }
}

/** A clear startup failure caused by missing or invalid venue data. */
class VenueDataException(message: String, cause: Throwable) : IllegalStateException(message, cause)
