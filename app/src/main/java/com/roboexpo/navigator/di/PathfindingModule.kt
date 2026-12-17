package com.roboexpo.navigator.di

import com.roboexpo.navigator.domain.pathfinding.AStarPathfinder
import com.roboexpo.navigator.domain.pathfinding.Pathfinder
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Provides the production pathfinder behind its domain interface. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PathfindingModule {
    @Binds
    @Singleton
    abstract fun bindPathfinder(pathfinder: AStarPathfinder): Pathfinder
}
