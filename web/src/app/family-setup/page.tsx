'use client'

import { useState } from 'react'
import { useAuth } from '@/context/AuthContext'
import { db } from '@/lib/firebase'
import {
    collection, addDoc, getDocs, query, where, doc, setDoc, updateDoc, serverTimestamp
} from 'firebase/firestore'
import toast from 'react-hot-toast'
import { useRouter } from 'next/navigation'

function generateInviteCode(): string {
    return Math.random().toString(36).substring(2, 8).toUpperCase()
}

export default function FamilySetupPage() {
    const { user } = useAuth()
    const router = useRouter()
    const [mode, setMode] = useState<'none' | 'create' | 'join'>('none')
    const [familyName, setFamilyName] = useState('')
    const [inviteCode, setInviteCode] = useState('')
    const [loading, setLoading] = useState(false)

    const createFamily = async () => {
        if (!user || !familyName.trim()) return
        setLoading(true)
        try {
            const code = generateInviteCode()
            const famRef = await addDoc(collection(db, 'families'), {
                name: familyName.trim(),
                inviteCode: code,
                createdBy: user.uid,
                createdAt: Date.now(),
                members: [user.uid],
            })
            await setDoc(doc(db, 'users', user.uid), {
                uid: user.uid,
                displayName: user.displayName ?? '',
                email: user.email ?? '',
                photoUrl: user.photoURL ?? '',
                familyId: famRef.id,
                role: 'admin',
            }, { merge: true })
            toast.success('Famiglia creata!')
            router.replace('/recipes')
        } catch (e) {
            toast.error('Errore nella creazione della famiglia.')
        } finally {
            setLoading(false)
        }
    }

    const joinFamily = async () => {
        if (!user || inviteCode.length !== 6) return
        setLoading(true)
        try {
            const q = query(collection(db, 'families'), where('inviteCode', '==', inviteCode.toUpperCase()))
            const snap = await getDocs(q)
            if (snap.empty) {
                toast.error('Codice invito non valido.')
                setLoading(false)
                return
            }
            const famDoc = snap.docs[0]
            await updateDoc(famDoc.ref, { members: [...(famDoc.data().members ?? []), user.uid] })
            await setDoc(doc(db, 'users', user.uid), {
                uid: user.uid,
                displayName: user.displayName ?? '',
                email: user.email ?? '',
                photoUrl: user.photoURL ?? '',
                familyId: famDoc.id,
                role: 'member',
            }, { merge: true })
            toast.success('Unito alla famiglia!')
            router.replace('/recipes')
        } catch {
            toast.error('Errore durante l\'accesso alla famiglia.')
        } finally {
            setLoading(false)
        }
    }

    return (
        <div className="login-page">
            <div className="login-card">
                <div className="login-logo">👨‍👩‍👧</div>
                <h1 className="login-title" style={{ fontSize: '1.5rem' }}>Configura la famiglia</h1>
                <p className="login-sub">Crea un gruppo o unisciti con un codice invito.</p>

                {mode === 'none' && (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                        <button className="btn btn-primary btn-full btn-lg" onClick={() => setMode('create')}>
                            Crea nuova famiglia
                        </button>
                        <button className="btn btn-outline btn-full btn-lg" onClick={() => setMode('join')}>
                            Unisciti con codice
                        </button>
                    </div>
                )}

                {mode === 'create' && (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
                        <div className="form-group">
                            <label className="label">Nome della famiglia</label>
                            <input
                                className="input"
                                placeholder="es. Famiglia Rossi"
                                value={familyName}
                                onChange={e => setFamilyName(e.target.value)}
                            />
                        </div>
                        <button
                            className="btn btn-primary btn-full"
                            onClick={createFamily}
                            disabled={!familyName.trim() || loading}
                        >
                            {loading ? 'Creazione...' : 'Crea'}
                        </button>
                        <button className="btn btn-ghost btn-sm" onClick={() => setMode('none')}>← Indietro</button>
                    </div>
                )}

                {mode === 'join' && (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
                        <div className="form-group">
                            <label className="label">Codice invito (6 caratteri)</label>
                            <input
                                className="input"
                                placeholder="ABC123"
                                value={inviteCode}
                                onChange={e => setInviteCode(e.target.value.toUpperCase().slice(0, 6))}
                                style={{ letterSpacing: '0.2em', textAlign: 'center', fontWeight: 600, fontSize: '1.25rem' }}
                            />
                        </div>
                        <button
                            className="btn btn-primary btn-full"
                            onClick={joinFamily}
                            disabled={inviteCode.length !== 6 || loading}
                        >
                            {loading ? 'Accesso...' : 'Unisciti'}
                        </button>
                        <button className="btn btn-ghost btn-sm" onClick={() => setMode('none')}>← Indietro</button>
                    </div>
                )}
            </div>
        </div>
    )
}
