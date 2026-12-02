package com.example.pulsecheck.api.services

import com.example.pulsecheck.api.models.*
import retrofit2.Response
import retrofit2.http.*

interface ContactApiService {
    
    @GET("/api/contacts/{userId}")
    suspend fun getContacts(@Path("userId") userId: Int): Response<ApiResponse<List<Contact>>>
    
    @POST("/api/contacts")
    suspend fun addContact(@Body request: ContactRequest): Response<ApiResponse<ContactMutationResponse>>
    
    @PUT("/api/contacts/{id}")
    suspend fun updateContact(
        @Path("id") contactId: Int,
        @Body request: ContactRequest
    ): Response<ApiResponse<ContactMutationResponse>>
    
    @DELETE("/api/contacts/{id}")
    suspend fun deleteContact(@Path("id") contactId: Int): Response<ApiResponse<Unit>>
    
    @GET("/api/contacts/{userId}/search")
    suspend fun searchContacts(
        @Path("userId") userId: Int,
        @Query("q") query: String
    ): Response<ApiResponse<List<Contact>>>
}
