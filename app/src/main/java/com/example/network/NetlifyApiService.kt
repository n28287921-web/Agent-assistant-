package com.example.network

import retrofit2.http.Body
import retrofit2.http.POST

interface NetlifyApiService {
    @POST(".netlify/functions/agent-sync")
    suspend fun syncAgentState(@Body request: AgentSyncRequest): AgentSyncResponse

    @POST(".netlify/functions/whatsapp-send")
    suspend fun sendWhatsAppCloud(@Body request: WhatsAppCloudRequest): ApiActionResponse

    @POST(".netlify/functions/instagram-publish")
    suspend fun publishInstagramGraph(@Body request: InstagramPublishRequest): ApiActionResponse
}
