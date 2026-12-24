package io.github.victorchavespc.bornal.dados

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Um dado pessoal, qualquer que seja o tipo (nota, ficha, plano...). O conteúdo é JSON cifrado,
 * então tipos novos não exigem mudar o banco.
 */
@Entity(tableName = "pessoal")
class RegistroPessoal(
    @PrimaryKey val id: String,
    val tipo: String,
    val conteudo: ByteArray,
    val alteradoEm: Long,
)

@Dao
interface PessoalDao {
    @Query("SELECT * FROM pessoal WHERE tipo = :tipo ORDER BY alteradoEm DESC")
    fun observar(tipo: String): Flow<List<RegistroPessoal>>

    @Query("SELECT * FROM pessoal WHERE id = :id")
    suspend fun um(id: String): RegistroPessoal?

    @Query("SELECT * FROM pessoal ORDER BY id")
    suspend fun todos(): List<RegistroPessoal>

    /** Muda a cada gravação ou exclusão: serve para saber quando refazer a cópia. */
    @Query("SELECT COUNT(*) || ':' || COALESCE(MAX(alteradoEm), 0) FROM pessoal")
    fun marca(): Flow<String>

    @Upsert
    suspend fun gravar(registros: List<RegistroPessoal>)

    @Query("DELETE FROM pessoal WHERE id = :id")
    suspend fun apagar(id: String)
}

/** Nunca use migração destrutiva: atualizar o app não pode apagar dados. */
@Database(entities = [RegistroPessoal::class], version = 1, exportSchema = true)
abstract class Banco : RoomDatabase() {
    abstract fun pessoal(): PessoalDao

    companion object {
        fun abrir(contexto: Context): Banco = Room.databaseBuilder(contexto, Banco::class.java, "bornal.db").build()
    }
}
