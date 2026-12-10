'use client'

import React, { useState, useEffect } from 'react'
import Link from 'next/link'
import { usePathname, useRouter } from 'next/navigation'
import { useAuth } from '@/context/AuthContext'
import Image from 'next/image'

const NAV_ITEMS = [
    { href: '/recipes', icon: '📖', label: 'Ricette' },
    { href: '/shopping', icon: '🛒', label: 'Lista Spesa' },
    { href: '/menu', icon: '📅', label: 'Menu' },
    { href: '/settings', icon: '⚙️', label: 'Impostazioni' },
]

interface AppLayoutProps {
    children: React.ReactNode
}

export default function AppLayout({ children }: AppLayoutProps) {
    const pathname = usePathname()
    const router = useRouter()
    const { user, familyId, loading, signOut } = useAuth()
    const [sidebarOpen, setSidebarOpen] = useState(false)

    useEffect(() => {
        if (!loading && !user) router.replace('/login')
        if (!loading && user && !familyId) router.replace('/family-setup')
    }, [user, familyId, loading, router])

    // Close sidebar on route change (mobile)
    useEffect(() => { setSidebarOpen(false) }, [pathname])

    if (loading || !user || !familyId) {
        return (
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '100vh' }}>
                <div className="spinner" />
            </div>
        )
    }

    const initials = (user.displayName ?? user.email ?? '?')
        .split(' ').map(w => w[0]).join('').toUpperCase().slice(0, 2)

    return (
        <div className="app-layout">
            {/* Sidebar overlay (mobile) */}
            <div
                className={`sidebar-overlay ${sidebarOpen ? 'open' : ''}`}
                onClick={() => setSidebarOpen(false)}
            />

            {/* Sidebar */}
            <nav className={`sidebar ${sidebarOpen ? 'open' : ''}`}>
                <div className="sidebar-logo">
                    <div className="sidebar-logo-icon">🍽️</div>
                    <div>
                        <div className="sidebar-logo-text">Food Manager</div>
                        <div className="sidebar-logo-sub">Gestione pasti</div>
                    </div>
                </div>

                <div className="sidebar-nav">
                    {NAV_ITEMS.map(item => (
                        <Link
                            key={item.href}
                            href={item.href}
                            className={`sidebar-nav-item ${pathname.startsWith(item.href) ? 'active' : ''}`}
                        >
                            <span className="nav-icon">{item.icon}</span>
                            {item.label}
                        </Link>
                    ))}
                </div>

                <div className="sidebar-footer">
                    <div className="sidebar-user" onClick={signOut} title="Clicca per uscire">
                        <div className="sidebar-user-avatar">
                            {user.photoURL
                                ? <img src={user.photoURL} alt="avatar" />
                                : initials}
                        </div>
                        <div className="sidebar-user-info">
                            <div className="sidebar-user-name">{user.displayName ?? 'Utente'}</div>
                            <div className="sidebar-user-email">{user.email}</div>
                        </div>
                        <span style={{ fontSize: 18, color: 'var(--color-on-surface-variant)' }}>↩</span>
                    </div>
                </div>
            </nav>

            {/* Main content */}
            <main className="main-content">
                {/* Mobile header */}
                <div style={{
                    display: 'none',
                    alignItems: 'center', justifyContent: 'space-between',
                    marginBottom: 20,
                }} className="mobile-header">
                    <button
                        className="btn btn-ghost btn-icon"
                        onClick={() => setSidebarOpen(true)}
                        style={{ fontSize: 22 }}
                    >☰</button>
                    <span style={{ fontWeight: 700, fontSize: '1.125rem' }}>Food Manager</span>
                    <div style={{ width: 40 }} />
                </div>

                {children}
            </main>

            {/* Bottom nav (mobile) */}
            <nav className="bottom-nav">
                <div className="bottom-nav-items">
                    {NAV_ITEMS.map(item => (
                        <Link
                            key={item.href}
                            href={item.href}
                            className={`bottom-nav-item ${pathname.startsWith(item.href) ? 'active' : ''}`}
                        >
                            <span className="nav-icon">{item.icon}</span>
                            {item.label}
                        </Link>
                    ))}
                </div>
            </nav>
        </div>
    )
}
