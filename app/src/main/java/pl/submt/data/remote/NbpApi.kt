package pl.submt.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.http.GET

interface NbpApi {
    @GET("exchangerates/tables/a/?format=json")
    suspend fun latestTable(): List<NbpTable>
}

@Serializable
data class NbpTable(val effectiveDate: String, val rates: List<NbpRate>)

@Serializable
data class NbpRate(val code: String, val mid: JsonPrimitive)
