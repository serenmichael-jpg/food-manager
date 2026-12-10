import type { Metadata, Viewport } from 'next'
import { AuthProvider } from '@/context/AuthContext'
import { Toaster } from 'react-hot-toast'
import './globals.css'

export const metadata: Metadata = {
    title: 'Food Manager',
    description: 'Pianifica i pasti in famiglia, in modo semplice e condiviso.',
    manifest: '/manifest.json',
    icons: { icon: '/favicon.ico', apple: '/icon-192.png' },
}

export const viewport: Viewport = {
    width: 'device-width',
    initialScale: 1,
    viewportFit: 'cover',
    themeColor: '#32632e',
}

export default function RootLayout({ children }: { children: React.ReactNode }) {
    return (
        <html lang="it">
            <head>
                <link rel="preconnect" href="https://fonts.googleapis.com" />
                <link rel="preconnect" href="https://fonts.gstatic.com" crossOrigin="anonymous" />
            </head>
            <body>
                <AuthProvider>
                    {children}
                    <Toaster
                        position="bottom-center"
                        toastOptions={{
                            style: {
                                background: '#1c1c17',
                                color: '#fdf9f0',
                                borderRadius: '9999px',
                                fontFamily: 'Inter, sans-serif',
                                fontWeight: 500,
                                padding: '12px 20px',
                            },
                            success: { iconTheme: { primary: '#32632e', secondary: '#fff' } },
                            error: { iconTheme: { primary: '#e74c3c', secondary: '#fff' } },
                        }}
                    />
                </AuthProvider>
            </body>
        </html>
    )
}
