'use client'

import { useEffect } from 'react'
import { useRouter } from 'next/navigation'
import { useAuth } from '@/context/AuthContext'

export default function HomePage() {
    const { user, familyId, loading } = useAuth()
    const router = useRouter()

    useEffect(() => {
        if (loading) return
        if (!user) {
            router.replace('/login')
        } else if (!familyId) {
            router.replace('/family-setup')
        } else {
            router.replace('/recipes')
        }
    }, [user, familyId, loading, router])

    return (
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '100vh' }}>
            <div className="spinner" />
        </div>
    )
}
