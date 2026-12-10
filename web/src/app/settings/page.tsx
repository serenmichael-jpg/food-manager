'use client'

import React, { useEffect, useState, useCallback } from 'react'
import AppLayout from '@/components/AppLayout'
import { useAuth } from '@/context/AuthContext'
import {
    doc, getDoc, collection, getDocs, query,
    updateDoc, arrayUnion, arrayRemove, onSnapshot
} from 'firebase/firestore'
import { db } from '@/lib/firebase'
import toast from 'react-hot-toast'
import { Family } from '@/types/models'

// ─── LocalStorage helpers (mirrors Android SharedPreferences) ─────────────────

const DEFAULTS = {
    darkMode: false,
    nickname: '',
    showRecipeImage: true,
    showRecipeCategory: true,
    showRecipePrepTime: true,
    showRecipeServings: true,
    showRecipeRating: true,
    showRecipeUsageCount: true,
    showNutritionalIndex: true,
    defaultMenuServings: 4,
    firstDayOfWeek: 1,
    breakfastEnabled: false,
    snackEnabled: false,
    lunchEnabled: true,
    dinnerEnabled: true,
}

type Settings = typeof DEFAULTS

function loadSettings(): Settings {
    if (typeof window === 'undefined') return { ...DEFAULTS }
    try {
        const raw = localStorage.getItem('foodmanager_settings')
        if (!raw) return { ...DEFAULTS }
        return { ...DEFAULTS, ...JSON.parse(raw) }
    } catch {
        return { ...DEFAULTS }
    }
}

function saveSettings(settings: Settings) {
    localStorage.setItem('foodmanager_settings', JSON.stringify(settings))
    // Propagate dark mode immediately
    document.documentElement.setAttribute('data-theme', settings.darkMode ? 'dark' : 'light')
}

// ─── Family data paths ────────────────────────────────────────────────────────
const DEFAULT_CATEGORIES = ['Antipasti', 'Primi', 'Secondi', 'Contorni', 'Dolci', 'Pizze', 'Zuppe', 'Altro']
const DEFAULT_INGREDIENTS = ["Aglio", "Burro", "Cipolla", "Farina", "Latte", "Olio extravergine d'oliva", "Pepe", "Sale", "Uova", "Zucchero"]
const DAYS_IT = ['Lunedì', 'Martedì', 'Mercoledì', 'Giovedì', 'Venerdì', 'Sabato', 'Domenica']

// ─── Sub-components ───────────────────────────────────────────────────────────

function SectionTitle({ children }: { children: React.ReactNode }) {
    return (
        <div style={{
            fontSize: '0.8rem', fontWeight: 700, letterSpacing: '0.1em',
            color: 'var(--color-primary)', textTransform: 'uppercase',
            padding: '20px 0 8px', borderBottom: '1px solid var(--color-outline-variant)',
            marginBottom: 4,
        }}>
            {children}
        </div>
    )
}

function SettingRow({
    icon, label, supporting, onClick, trailing,
}: {
    icon: string
    label: string
    supporting?: string
    onClick?: () => void
    trailing?: React.ReactNode
}) {
    return (
        <div
            onClick={onClick}
            style={{
                display: 'flex', alignItems: 'center', gap: 14,
                padding: '14px 0', borderBottom: '1px solid var(--color-outline-variant)',
                cursor: onClick ? 'pointer' : 'default',
            }}
        >
            <span style={{ fontSize: 20, width: 28, textAlign: 'center', flexShrink: 0 }}>{icon}</span>
            <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontWeight: 500, fontSize: '0.95rem' }}>{label}</div>
                {supporting && <div style={{ fontSize: '0.8rem', color: 'var(--color-on-surface-variant)', marginTop: 2 }}>{supporting}</div>}
            </div>
            {trailing && <div style={{ flexShrink: 0 }}>{trailing}</div>}
        </div>
    )
}

function Toggle({ checked, onChange }: { checked: boolean; onChange: (v: boolean) => void }) {
    return (
        <button
            onClick={e => { e.stopPropagation(); onChange(!checked) }}
            style={{
                position: 'relative', width: 48, height: 26, borderRadius: 99,
                background: checked ? 'var(--color-primary)' : 'var(--color-outline)',
                border: 'none', cursor: 'pointer', transition: 'background 0.2s', flexShrink: 0, padding: 0,
            }}
            role="switch" aria-checked={checked}
        >
            <span style={{
                position: 'absolute', top: 3, left: checked ? 24 : 4,
                width: 20, height: 20, borderRadius: '50%', background: 'white',
                transition: 'left 0.2s', display: 'block',
                boxShadow: '0 1px 4px rgba(0,0,0,0.25)',
            }} />
        </button>
    )
}

function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: React.ReactNode }) {
    return (
        <div className="modal-overlay" onClick={onClose}>
            <div className="modal" onClick={e => e.stopPropagation()} style={{ maxWidth: 480, width: '100%' }}>
                <h2 className="modal-title">{title}</h2>
                {children}
            </div>
        </div>
    )
}

// ─── Main Component ───────────────────────────────────────────────────────────

export default function SettingsPage() {
    const { user, familyId, signOut } = useAuth()
    const [family, setFamily] = useState<Family | null>(null)
    const [settings, setSettings] = useState<Settings>(loadSettings)

    // Family data (Firestore)
    const [categories, setCategories] = useState<string[]>(DEFAULT_CATEGORIES)
    const [ingredients, setIngredients] = useState<string[]>(DEFAULT_INGREDIENTS)

    // Modal state
    const [showNicknameDialog, setShowNicknameDialog] = useState(false)
    const [showServingsDialog, setShowServingsDialog] = useState(false)
    const [showCategoryDialog, setShowCategoryDialog] = useState(false)
    const [showIngredientDialog, setShowIngredientDialog] = useState(false)

    // Temp dialog inputs
    const [tempNickname, setTempNickname] = useState('')
    const [tempServings, setTempServings] = useState('')
    const [newCategory, setNewCategory] = useState('')
    const [newIngredient, setNewIngredient] = useState('')

    // Load family info
    useEffect(() => {
        if (!familyId) return
        getDoc(doc(db, 'families', familyId)).then(snap => {
            if (snap.exists()) setFamily({ id: snap.id, ...snap.data() } as Family)
        })
    }, [familyId])

    // Load categories and ingredients from Firestore (family-level)
    useEffect(() => {
        if (!familyId) return
        const familyDoc = doc(db, 'families', familyId)
        const unsub = onSnapshot(familyDoc, snap => {
            if (!snap.exists()) return
            const data = snap.data()
            if (data.categories?.length) setCategories([...data.categories].sort())
            if (data.ingredients?.length) setIngredients([...data.ingredients].sort())
        })
        return () => unsub()
    }, [familyId])

    // Apply dark mode on load
    useEffect(() => {
        document.documentElement.setAttribute('data-theme', settings.darkMode ? 'dark' : 'light')
    }, [])

    const updateSetting = useCallback(<K extends keyof Settings>(key: K, value: Settings[K]) => {
        setSettings(prev => {
            const next = { ...prev, [key]: value }
            saveSettings(next)
            return next
        })
    }, [])

    const copyInviteCode = () => {
        if (family?.inviteCode) {
            navigator.clipboard.writeText(family.inviteCode)
            toast.success('Codice copiato!')
        }
    }

    // Category management
    const addCategory = async () => {
        const cat = newCategory.trim().replace(/^\w/, c => c.toUpperCase())
        if (!cat || categories.includes(cat)) return
        await updateDoc(doc(db, 'families', familyId!), { categories: arrayUnion(cat) })
        setNewCategory('')
        toast.success('Categoria aggiunta')
    }

    const removeCategory = async (cat: string) => {
        // Check if used (client-side check over recipe collection)
        try {
            const recipesSnap = await getDocs(query(collection(db, 'families', familyId!, 'recipes')))
            const isUsed = recipesSnap.docs.some(d => d.data().category === cat)
            if (isUsed) {
                toast.error('Impossibile eliminare: categoria in uso da alcune ricette')
                return
            }
            await updateDoc(doc(db, 'families', familyId!), { categories: arrayRemove(cat) })
            toast.success('Categoria eliminata')
        } catch {
            toast.error('Errore durante l\'eliminazione')
        }
    }

    // Ingredient management
    const addIngredient = async () => {
        const ing = newIngredient.trim().replace(/^\w/, c => c.toUpperCase())
        if (!ing || ingredients.includes(ing)) return
        await updateDoc(doc(db, 'families', familyId!), { ingredients: arrayUnion(ing) })
        setNewIngredient('')
        toast.success('Ingrediente aggiunto')
    }

    const removeIngredient = async (ing: string) => {
        try {
            const recipesSnap = await getDocs(query(collection(db, 'families', familyId!, 'recipes')))
            const isUsed = recipesSnap.docs.some(d =>
                (d.data().ingredients ?? []).some((i: any) => i.name?.trim().toLowerCase() === ing.trim().toLowerCase())
            )
            if (isUsed) {
                toast.error('Impossibile eliminare: ingrediente utilizzato in alcune ricette')
                return
            }
            await updateDoc(doc(db, 'families', familyId!), { ingredients: arrayRemove(ing) })
            toast.success('Ingrediente eliminato')
        } catch {
            toast.error('Errore durante l\'eliminazione')
        }
    }

    const initials = ((user?.displayName ?? user?.email ?? '?').split(' ').map((w: string) => w[0]).join('').toUpperCase().slice(0, 2))

    return (
        <AppLayout>
            <div className="page-header" style={{ marginBottom: 8 }}>
                <h1 className="page-title">Impostazioni</h1>
                <p className="page-subtitle">Personalizza la tua esperienza</p>
            </div>

            <div style={{ maxWidth: 600, paddingBottom: 80 }}>

                {/* ── ACCOUNT ─────────────────────────────────────────────── */}
                <SectionTitle>Account</SectionTitle>

                {/* User card */}
                <div style={{
                    display: 'flex', alignItems: 'center', gap: 16,
                    padding: '14px 0', borderBottom: '1px solid var(--color-outline-variant)'
                }}>
                    <div style={{
                        width: 52, height: 52, borderRadius: '50%', flexShrink: 0,
                        background: 'var(--color-primary)', color: 'white',
                        display: 'flex', alignItems: 'center', justifyContent: 'center',
                        fontSize: 20, fontWeight: 'bold', overflow: 'hidden'
                    }}>
                        {user?.photoURL
                            ? <img src={user.photoURL} alt="avatar" style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                            : initials}
                    </div>
                    <div>
                        <div style={{ fontWeight: 600 }}>{user?.displayName || 'Utente'}</div>
                        <div style={{ fontSize: '0.85rem', color: 'var(--color-on-surface-variant)' }}>{user?.email}</div>
                    </div>
                </div>

                <SettingRow
                    icon="🏷️"
                    label="Nickname"
                    supporting={settings.nickname || 'Non impostato'}
                    onClick={() => { setTempNickname(settings.nickname); setShowNicknameDialog(true) }}
                    trailing={<span style={{ color: 'var(--color-on-surface-variant)', fontSize: 18 }}>›</span>}
                />

                <SettingRow
                    icon="👨‍👩‍👧"
                    label="Famiglia"
                    supporting={family?.name ?? 'Caricamento...'}
                />

                <SettingRow
                    icon="🔑"
                    label="Codice di Invito"
                    supporting={family?.inviteCode ?? '...'}
                    onClick={copyInviteCode}
                    trailing={<span style={{ color: 'var(--color-primary)', fontSize: '0.85rem', fontWeight: 600 }}>Copia</span>}
                />

                <SettingRow
                    icon="🌙"
                    label="Tema Scuro"
                    supporting={settings.darkMode ? 'Attivato' : 'Disattivato'}
                    onClick={() => updateSetting('darkMode', !settings.darkMode)}
                    trailing={<Toggle checked={settings.darkMode} onChange={v => updateSetting('darkMode', v)} />}
                />

                {/* ── RICETTE (visibilità schede) ────────────────────────── */}
                <SectionTitle>Ricette — Visibilità info nelle schede</SectionTitle>

                {([
                    { key: 'showRecipeImage', label: 'Immagine copertina' },
                    { key: 'showRecipeCategory', label: 'Categoria' },
                    { key: 'showRecipePrepTime', label: 'Tempo di preparazione' },
                    { key: 'showRecipeServings', label: 'Numero porzioni' },
                    { key: 'showRecipeRating', label: 'Voto' },
                    { key: 'showRecipeUsageCount', label: 'Utilizzi nel menu' },
                    { key: 'showNutritionalIndex', label: 'Indice nutrizionale' },
                ] as { key: keyof Settings; label: string }[]).map(({ key, label }) => (
                    <SettingRow
                        key={key}
                        icon="👁️"
                        label={label}
                        onClick={() => updateSetting(key, !settings[key])}
                        trailing={<Toggle checked={settings[key] as boolean} onChange={v => updateSetting(key, v)} />}
                    />
                ))}

                {/* ── PASTI SETTIMANALI ──────────────────────────────────── */}
                <SectionTitle>Pasti Settimanali — Agisce sui nuovi menù</SectionTitle>

                <SettingRow
                    icon="👥"
                    label="Porzioni di default nel Menù"
                    supporting={`${settings.defaultMenuServings} persone`}
                    onClick={() => { setTempServings(String(settings.defaultMenuServings)); setShowServingsDialog(true) }}
                    trailing={<span style={{ color: 'var(--color-on-surface-variant)', fontSize: 18 }}>›</span>}
                />

                <div style={{ padding: '14px 0', borderBottom: '1px solid var(--color-outline-variant)' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 14, marginBottom: 8 }}>
                        <span style={{ fontSize: 20, width: 28, textAlign: 'center' }}>📅</span>
                        <div style={{ fontWeight: 500, fontSize: '0.95rem' }}>Giorno di inizio settimana</div>
                    </div>
                    <select
                        value={settings.firstDayOfWeek}
                        onChange={e => updateSetting('firstDayOfWeek', parseInt(e.target.value))}
                        className="input"
                        style={{ marginLeft: 42, width: 'calc(100% - 42px)', fontSize: '0.9rem' }}
                    >
                        {DAYS_IT.map((d, i) => <option key={i + 1} value={i + 1}>{d}</option>)}
                    </select>
                </div>

                {([
                    { key: 'breakfastEnabled', label: 'Colazione', icon: '☕' },
                    { key: 'snackEnabled', label: 'Spuntino', icon: '🍎' },
                    { key: 'lunchEnabled', label: 'Pranzo', icon: '☀️' },
                    { key: 'dinnerEnabled', label: 'Cena', icon: '🌙' },
                ] as { key: keyof Settings; label: string; icon: string }[]).map(({ key, label, icon }) => (
                    <SettingRow
                        key={key}
                        icon={icon}
                        label={label}
                        onClick={() => updateSetting(key, !settings[key])}
                        trailing={<Toggle checked={settings[key] as boolean} onChange={v => updateSetting(key, v)} />}
                    />
                ))}

                {/* ── GESTIONE DATI FAMIGLIA ─────────────────────────────── */}
                <SectionTitle>Gestione Dati Famiglia</SectionTitle>

                <SettingRow
                    icon="🏷️"
                    label="Gestisci categorie"
                    supporting={`${categories.length} categorie`}
                    onClick={() => setShowCategoryDialog(true)}
                    trailing={<span style={{ color: 'var(--color-on-surface-variant)', fontSize: 18 }}>›</span>}
                />

                <SettingRow
                    icon="🥕"
                    label="Gestisci ingredienti"
                    supporting={`${ingredients.length} ingredienti`}
                    onClick={() => setShowIngredientDialog(true)}
                    trailing={<span style={{ color: 'var(--color-on-surface-variant)', fontSize: 18 }}>›</span>}
                />

                {/* ── ACCOUNT ACTIONS ────────────────────────────────────── */}
                <SectionTitle>Account</SectionTitle>

                <button
                    onClick={signOut}
                    style={{
                        display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 10,
                        width: '100%', padding: '14px 20px', marginTop: 8,
                        borderRadius: 16, border: 'none', cursor: 'pointer',
                        background: '#fee2e2', color: '#dc2626',
                        fontWeight: 600, fontSize: '1rem',
                    }}
                >
                    🚪 Esci dall'account
                </button>

                <p style={{ textAlign: 'center', fontSize: '0.75rem', color: 'var(--color-on-surface-variant)', marginTop: 16 }}>
                    Food Manager Web v0.2.0
                </p>
            </div>

            {/* ── MODALS ──────────────────────────────────────────────────── */}

            {/* Nickname */}
            {showNicknameDialog && (
                <Modal title="Imposta Nickname" onClose={() => setShowNicknameDialog(false)}>
                    <div className="form-group" style={{ marginBottom: 20 }}>
                        <label className="label">Nickname</label>
                        <input
                            className="input" autoFocus
                            value={tempNickname}
                            onChange={e => setTempNickname(e.target.value)}
                            onKeyDown={e => {
                                if (e.key === 'Enter') {
                                    updateSetting('nickname', tempNickname.trim())
                                    setShowNicknameDialog(false)
                                }
                            }}
                        />
                    </div>
                    <div className="modal-actions">
                        <button className="btn btn-outline" onClick={() => setShowNicknameDialog(false)}>Annulla</button>
                        <button className="btn btn-primary" onClick={() => {
                            updateSetting('nickname', tempNickname.trim())
                            setShowNicknameDialog(false)
                            toast.success('Nickname aggiornato')
                        }}>Salva</button>
                    </div>
                </Modal>
            )}

            {/* Default servings */}
            {showServingsDialog && (
                <Modal title="Imposta Porzioni Default" onClose={() => setShowServingsDialog(false)}>
                    <div className="form-group" style={{ marginBottom: 20 }}>
                        <label className="label">Numero persone</label>
                        <input
                            className="input" type="number" min={1} max={20} autoFocus
                            value={tempServings}
                            onChange={e => setTempServings(e.target.value)}
                            onKeyDown={e => {
                                if (e.key === 'Enter') {
                                    const s = parseInt(tempServings) || 4
                                    updateSetting('defaultMenuServings', s > 0 ? s : 4)
                                    setShowServingsDialog(false)
                                }
                            }}
                        />
                    </div>
                    <div className="modal-actions">
                        <button className="btn btn-outline" onClick={() => setShowServingsDialog(false)}>Annulla</button>
                        <button className="btn btn-primary" onClick={() => {
                            const s = parseInt(tempServings) || 4
                            updateSetting('defaultMenuServings', s > 0 ? s : 4)
                            setShowServingsDialog(false)
                            toast.success('Porzioni aggiornate')
                        }}>Salva</button>
                    </div>
                </Modal>
            )}

            {/* Categories */}
            {showCategoryDialog && (
                <Modal title="Categorie Ricette" onClose={() => setShowCategoryDialog(false)}>
                    <div style={{ display: 'flex', gap: 8, marginBottom: 16 }}>
                        <input
                            className="input" placeholder="Nuova categoria" value={newCategory}
                            onChange={e => setNewCategory(e.target.value)}
                            onKeyDown={e => e.key === 'Enter' && addCategory()}
                            style={{ flex: 1 }}
                        />
                        <button className="btn btn-primary btn-sm" onClick={addCategory} disabled={!newCategory.trim()}>
                            +
                        </button>
                    </div>
                    <div style={{ maxHeight: 320, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 2 }}>
                        {categories.map(cat => (
                            <div key={cat} style={{
                                display: 'flex', alignItems: 'center', justifyContent: 'space-between',
                                padding: '10px 0', borderBottom: '1px solid var(--color-outline-variant)'
                            }}>
                                <span>{cat}</span>
                                <button
                                    className="btn btn-ghost btn-icon"
                                    onClick={() => removeCategory(cat)}
                                    style={{ color: '#dc2626', fontSize: 16 }}
                                    title="Elimina"
                                >🗑️</button>
                            </div>
                        ))}
                    </div>
                    <div className="modal-actions" style={{ marginTop: 12 }}>
                        <button className="btn btn-primary" onClick={() => setShowCategoryDialog(false)}>Chiudi</button>
                    </div>
                </Modal>
            )}

            {/* Ingredients */}
            {showIngredientDialog && (
                <Modal title="Ingredienti Censiti" onClose={() => setShowIngredientDialog(false)}>
                    <div style={{ display: 'flex', gap: 8, marginBottom: 16 }}>
                        <input
                            className="input" placeholder="Nuovo ingrediente" value={newIngredient}
                            onChange={e => setNewIngredient(e.target.value)}
                            onKeyDown={e => e.key === 'Enter' && addIngredient()}
                            style={{ flex: 1 }}
                        />
                        <button className="btn btn-primary btn-sm" onClick={addIngredient} disabled={!newIngredient.trim()}>
                            +
                        </button>
                    </div>
                    <div style={{ maxHeight: 320, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 2 }}>
                        {ingredients.map(ing => (
                            <div key={ing} style={{
                                display: 'flex', alignItems: 'center', justifyContent: 'space-between',
                                padding: '10px 0', borderBottom: '1px solid var(--color-outline-variant)'
                            }}>
                                <span>{ing}</span>
                                <button
                                    className="btn btn-ghost btn-icon"
                                    onClick={() => removeIngredient(ing)}
                                    style={{ color: '#dc2626', fontSize: 16 }}
                                    title="Elimina"
                                >🗑️</button>
                            </div>
                        ))}
                    </div>
                    <div className="modal-actions" style={{ marginTop: 12 }}>
                        <button className="btn btn-primary" onClick={() => setShowIngredientDialog(false)}>Chiudi</button>
                    </div>
                </Modal>
            )}
        </AppLayout>
    )
}
