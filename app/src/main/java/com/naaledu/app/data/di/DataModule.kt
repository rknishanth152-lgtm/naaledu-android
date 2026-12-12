package com.naaledu.app.data.di

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.naaledu.app.data.AttendanceRepositoryImpl
import com.naaledu.app.data.AuthRepositoryImpl
import com.naaledu.app.data.FarmRepositoryImpl
import com.naaledu.app.data.FarmSessionSource
import com.naaledu.app.data.FarmSessionStore
import com.naaledu.app.data.FirestoreConfig
import com.naaledu.app.data.MoneyAndSettlementRepositoryImpl
import com.naaledu.app.data.WorkerPhotoRepositoryImpl
import com.naaledu.app.domain.repository.AttendanceRepository
import com.naaledu.app.domain.repository.AuthRepository
import com.naaledu.app.domain.repository.FarmRepository
import com.naaledu.app.domain.repository.MoneyAndSettlementRepository
import com.naaledu.app.domain.repository.WorkerPhotoRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FirebaseProvideModule {

    @Provides
    @Singleton
    fun provideFirebaseFirestore(firestoreConfig: FirestoreConfig): FirebaseFirestore =
        firestoreConfig.initializeFirebase()

    @Provides
    @Singleton
    fun provideFirebaseAuth(firestoreConfig: FirestoreConfig): FirebaseAuth {
        firestoreConfig.initializeFirebase()
        return FirebaseAuth.getInstance()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindFarmRepository(impl: FarmRepositoryImpl): FarmRepository

    @Binds
    @Singleton
    abstract fun bindAttendanceRepository(impl: AttendanceRepositoryImpl): AttendanceRepository

    @Binds
    @Singleton
    abstract fun bindMoneyAndSettlementRepository(
        impl: MoneyAndSettlementRepositoryImpl,
    ): MoneyAndSettlementRepository

    @Binds
    @Singleton
    abstract fun bindWorkerPhotoRepository(impl: WorkerPhotoRepositoryImpl): WorkerPhotoRepository

    @Binds
    @Singleton
    abstract fun bindFarmSessionSource(impl: FarmSessionStore): FarmSessionSource
}
