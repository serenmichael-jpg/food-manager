package com.seren.foodmanager.di

import com.seren.foodmanager.data.repository.AuthRepository
import com.seren.foodmanager.data.repository.FamilyRepository
import com.seren.foodmanager.data.repository.MenuRepository
import com.seren.foodmanager.data.repository.RecipeRepository
import com.seren.foodmanager.data.repository.ShoppingListRepository
import com.seren.foodmanager.data.repository.impl.AuthRepositoryImpl
import com.seren.foodmanager.data.repository.impl.FamilyRepositoryImpl
import com.seren.foodmanager.data.repository.impl.MenuRepositoryImpl
import com.seren.foodmanager.data.repository.impl.RecipeRepositoryImpl
import com.seren.foodmanager.data.repository.impl.ShoppingListRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds @Singleton
    abstract fun bindRecipeRepository(impl: RecipeRepositoryImpl): RecipeRepository

    @Binds @Singleton
    abstract fun bindMenuRepository(impl: MenuRepositoryImpl): MenuRepository

    @Binds @Singleton
    abstract fun bindShoppingListRepository(impl: ShoppingListRepositoryImpl): ShoppingListRepository

    @Binds @Singleton
    abstract fun bindFamilyRepository(impl: FamilyRepositoryImpl): FamilyRepository

    @Binds @Singleton
    abstract fun bindImageRepository(impl: com.seren.foodmanager.data.repository.impl.ImageRepositoryImpl): com.seren.foodmanager.data.repository.ImageRepository

    @Binds @Singleton
    abstract fun bindSettingsRepository(impl: com.seren.foodmanager.data.repository.impl.SettingsRepositoryImpl): com.seren.foodmanager.data.repository.SettingsRepository
}
