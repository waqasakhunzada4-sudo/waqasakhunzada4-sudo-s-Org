package com.example.config

/**
 * Public Supabase client configuration for Gym Sales Tracker.
 *
 * SECURITY NOTE:
 * - Only the public Project URL and publishable/anon key belong in client config.
 * - Row Level Security (RLS) on every PostgreSQL table and private Storage bucket
 *   enforces multi-tenant isolation and role boundaries.
 * - Never place a service_role key, database password, or personal access token here.
 */
object SupabaseConfig {
    const val SUPABASE_URL: String = "https://gesuejakaujocdfnufmn.supabase.co"
    const val SUPABASE_ANON_KEY: String =
        "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imdlc3VlamFrYXVqb2NkZm51Zm1uIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTYzMDcxNzcsImV4cCI6MjExMTg4MzE3N30.jMVXZY1PFJJW7brcyIXp1oUdM-jBOs2FRomF1nVeE_4"

    const val RECEIPTS_BUCKET: String = "payment-receipts"
    const val DEFAULT_CURRENCY: String = "PKR"
    const val DEFAULT_CURRENCY_SYMBOL: String = "Rs."

    // Sync backoff bounds
    const val MAX_SYNC_RETRIES: Int = 5
    const val INITIAL_BACKOFF_MS: Long = 2_000L
    const val SIGNED_URL_EXPIRY_SECONDS: Int = 120
}
