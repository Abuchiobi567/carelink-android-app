package com.example.carelink.data.models

// one row in the profiles table (the account itself lives in Supabase Auth)
data class User(
    val id: String,
    val name: String,
    val role: String
)
