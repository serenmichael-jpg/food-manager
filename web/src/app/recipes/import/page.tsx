'use client'

import React, { useState } from 'react'
import { useRouter } from 'next/navigation'
import AppLayout from '@/components/AppLayout'
import { useAuth } from '@/context/AuthContext'
import { Recipe, RecipeIngredient } from '@/types/models'
import { collection, addDoc } from 'firebase/firestore'
import { db } from '@/lib/firebase'
import toast from 'react-hot-toast'

type ImportType = 'url' | 'text' | 'image'

export default function ImportRecipePage() {
    const router = useRouter()
    const { user, familyId } = useAuth()
    const [tab, setTab] = useState<ImportType>('url')

    // Inputs
    const [urlInput, setUrlInput] = useState('')
    const [textInput, setTextInput] = useState('')
    const [imageInput, setImageInput] = useState<string | null>(null)

    // State
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')
    const [previewRecipe, setPreviewRecipe] = useState<Recipe | null>(null)

    const startManualRecipe = () => {
        setPreviewRecipe({
            id: '',
            familyId: familyId!,
            createdBy: user?.uid!,
            authorName: user?.displayName || '',
            authorNickname: '',
            createdAt: Date.now(),
            name: '',
            category: 'Altro',
            servings: 2,
            prepTimeMinutes: 0,
            imageUrl: '',
            ingredients: [],
            instructions: '',
            tags: [],
            rating: 0,
            usageCount: 0,
            calories: 0,
            carbohydrates: 0,
            fats: 0,
            proteins: 0,
            nutritionalIndex: 0
        })
    }

    const handleImport = async (type: ImportType) => {
        let content = ''
        if (type === 'url') {
            if (!urlInput.trim()) return setError('Inserisci un URL valido')
            content = urlInput
        } else if (type === 'text') {
            if (!textInput.trim()) return setError('Incolla il testo della ricetta')
            content = textInput
        } else if (type === 'image') {
            if (!imageInput) return setError('Seleziona un\'immagine')
            content = imageInput
        }

        setError('')
        setLoading(true)
        console.log('inviando', type)

        try {
            const res = await fetch('/api/parse-recipe', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    type,
                    content,
                    existingIngredients: [] // Could be populated from settings/family
                })
            })

            const data = await res.json()
            if (!res.ok) throw new Error(data.error || 'Errore del server')

            setPreviewRecipe({
                id: '', // Empty initially
                familyId: familyId!,
                createdBy: user?.uid!,
                authorName: user?.displayName || '',
                authorNickname: '',
                createdAt: Date.now(),
                imageUrl: '',
                tags: [],
                rating: 0,
                usageCount: 0,
                calories: 0,
                carbohydrates: 0,
                fats: 0,
                proteins: 0,
                nutritionalIndex: 0,
                ...data.recipe
            })

        } catch (err: any) {
            setError(err.message)
            toast.error(err.message)
        } finally {
            setLoading(false)
        }
    }

    const handleImageChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        const file = e.target.files?.[0]
        if (!file) return

        const reader = new FileReader()
        reader.onloadend = () => {
            setImageInput(reader.result as string)
        }
        reader.readAsDataURL(file)
    }

    const saveRecipe = async (recipe: Recipe) => {
        try {
            setLoading(true)
            const ref = collection(db, 'families', familyId!, 'recipes')
            await addDoc(ref, recipe)
            toast.success('Ricetta salvata!')
            router.push('/recipes')
        } catch (err: any) {
            toast.error('Errore durante il salvataggio')
            setLoading(false)
        }
    }

    if (previewRecipe) {
        return (
            <AppLayout>
                <div style={{ padding: '0 16px 32px' }}>
                    <h2 style={{ marginBottom: 16 }}>Modifica e Conferma</h2>
                    {/* Basic editor for preview */}
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
                        <InputField label="Nome ricetta" value={previewRecipe.name} onChange={v => setPreviewRecipe({ ...previewRecipe, name: v })} />

                        <div style={{ display: 'flex', gap: 16 }}>
                            <div style={{ flex: 1 }}>
                                <InputField label="Porzioni" value={previewRecipe.servings.toString()} onChange={v => setPreviewRecipe({ ...previewRecipe, servings: parseInt(v) || 0 })} type="number" />
                            </div>
                            <div style={{ flex: 1 }}>
                                <InputField label="Tempo (min)" value={previewRecipe.prepTimeMinutes.toString()} onChange={v => setPreviewRecipe({ ...previewRecipe, prepTimeMinutes: parseInt(v) || 0 })} type="number" />
                            </div>
                        </div>

                        <div>
                            <span style={{ fontWeight: 'bold' }}>Ingredienti (1 per riga: q.tà unita nome)</span>
                            <textarea style={{ width: '100%', border: '1px solid #ccc', borderRadius: 8, padding: 8, minHeight: 120 }}
                                value={previewRecipe.ingredients.map(i => `${i.quantity} ${i.unit} ${i.name}`.trim()).join('\n')}
                                onChange={e => {
                                    const lines = e.target.value.split('\n')
                                    const parsed = lines.map(line => {
                                        const l = line.trim()
                                        if (!l) return null
                                        // Match format: 300 g pomodori
                                        const m = l.match(/^([\d.,\/xXq.b.]+)?\s*([a-zA-Z]+)?\s*(.*)$/i)
                                        if (!m) return { name: l.trim(), quantity: '', unit: '' }
                                        return { quantity: m[1] || '', unit: m[2] || '', name: m[3] || l }
                                    }).filter(Boolean)
                                    setPreviewRecipe({ ...previewRecipe, ingredients: parsed as any })
                                }}
                            />
                        </div>

                        <div>
                            <span style={{ fontWeight: 'bold' }}>Procedimento</span>
                            <textarea style={{ width: '100%', border: '1px solid #ccc', borderRadius: 8, padding: 8, minHeight: 120 }}
                                value={previewRecipe.instructions} onChange={e => setPreviewRecipe({ ...previewRecipe, instructions: e.target.value })} />
                        </div>

                        <div style={{ display: 'flex', gap: 16, marginTop: 16 }}>
                            <button className="btn btn-outline" onClick={() => setPreviewRecipe(null)} style={{ flex: 1 }}>
                                Annulla
                            </button>
                            <button className="btn btn-primary" onClick={() => saveRecipe(previewRecipe)} style={{ flex: 1 }} disabled={loading}>
                                {loading ? 'Salvataggio...' : 'Salva ricetta'}
                            </button>
                        </div>
                    </div>
                </div>
            </AppLayout>
        )
    }

    return (
        <AppLayout>
            <div className="page-header" style={{ marginBottom: 20 }}>
                <h1 className="page-title">Importa Ricetta</h1>
                <p className="page-subtitle">Usa l'Intelligenza Artificiale per estrarre la ricetta</p>
            </div>

            <div style={{ display: 'flex', gap: 8, marginBottom: 24, borderBottom: '1px solid #e0e0e0', flexWrap: 'wrap' }}>
                <button className={`tab-btn ${tab === 'url' ? 'active' : ''}`} onClick={() => setTab('url')}
                    style={{ padding: '8px 16px', background: 'transparent', border: 'none', borderBottom: tab === 'url' ? '2px solid #32632e' : '2px solid transparent', fontWeight: tab === 'url' ? 'bold' : 'normal', cursor: 'pointer' }}>🌐 Da URL</button>
                <button className={`tab-btn ${tab === 'text' ? 'active' : ''}`} onClick={() => setTab('text')}
                    style={{ padding: '8px 16px', background: 'transparent', border: 'none', borderBottom: tab === 'text' ? '2px solid #32632e' : '2px solid transparent', fontWeight: tab === 'text' ? 'bold' : 'normal', cursor: 'pointer' }}>📄 Testo</button>
                <button className={`tab-btn ${tab === 'image' ? 'active' : ''}`} onClick={() => setTab('image')}
                    style={{ padding: '8px 16px', background: 'transparent', border: 'none', borderBottom: tab === 'image' ? '2px solid #32632e' : '2px solid transparent', fontWeight: tab === 'image' ? 'bold' : 'normal', cursor: 'pointer' }}>📸 Foto</button>

                <div style={{ flex: 1 }} />
                <button className="btn btn-outline btn-sm" onClick={startManualRecipe} style={{ marginBottom: 8 }}>
                    ✍️ Scrivi Manualmente
                </button>
            </div>

            {error && (
                <div style={{ background: '#fce4e4', color: '#c0392b', padding: 12, borderRadius: 8, marginBottom: 16 }}>
                    ⚠️ {error}
                </div>
            )}

            {loading ? (
                <div style={{ textAlign: 'center', padding: 40 }}>
                    <div className="spinner" style={{ margin: '0 auto 16px' }}></div>
                    <p style={{ color: '#555' }}>Gemini AI sta leggendo la ricetta...</p>
                </div>
            ) : (
                <>
                    {tab === 'url' && (
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
                            <p style={{ color: '#555' }}>Incolla il link di una ricetta dal web e Gemini la analizzerà per te.</p>
                            <input type="url" placeholder="https://..." value={urlInput} onChange={e => setUrlInput(e.target.value)}
                                style={{ width: '100%', padding: '12px', border: '1px solid #ccc', borderRadius: 8 }} />
                            <button className="btn btn-primary" onClick={() => handleImport('url')} disabled={!urlInput.trim()}>
                                Importa da URL
                            </button>
                        </div>
                    )}

                    {tab === 'text' && (
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
                            <p style={{ color: '#555' }}>Incolla qui il testo di un social, email o PDF.</p>
                            <textarea placeholder="Testo della ricetta..." value={textInput} onChange={e => setTextInput(e.target.value)}
                                style={{ width: '100%', padding: '12px', border: '1px solid #ccc', borderRadius: 8, minHeight: 180 }} />
                            <button className="btn btn-primary" onClick={() => handleImport('text')} disabled={!textInput.trim()}>
                                Analizza Testo
                            </button>
                        </div>
                    )}

                    {tab === 'image' && (
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
                            <p style={{ color: '#555' }}>Scatta una foto a un libro oppure seleziona l'immagine della ricetta.</p>

                            {imageInput ? (
                                <div style={{ textAlign: 'center' }}>
                                    <img src={imageInput} alt="Preview" style={{ maxWidth: '100%', maxHeight: 300, borderRadius: 12, objectFit: 'contain' }} />
                                    <br />
                                    <button className="btn btn-outline" onClick={() => setImageInput(null)} style={{ marginTop: 16 }}>Rimuovi foto</button>
                                </div>
                            ) : (
                                <label style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', background: '#f5f5f5', border: '2px dashed #ccc', borderRadius: 12, padding: 40, cursor: 'pointer' }}>
                                    <div style={{ textAlign: 'center' }}>
                                        <div style={{ fontSize: 32, marginBottom: 8 }}>📸</div>
                                        <div>Scatta Foto / Galleria</div>
                                    </div>
                                    {/* Capture="environment" attempts to open the back camera on mobile directly */}
                                    <input type="file" accept="image/*" style={{ display: 'none' }} onChange={handleImageChange} />
                                </label>
                            )}

                            <button className="btn btn-primary" onClick={() => handleImport('image')} disabled={!imageInput}>
                                Estrai dalla Foto
                            </button>
                        </div>
                    )}
                </>
            )}
        </AppLayout>
    )
}

function InputField({ label, value, onChange, type = 'text' }: { label: string, value: string, onChange: (v: string) => void, type?: string }) {
    return (
        <label style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <span style={{ fontSize: '0.85rem', color: '#666' }}>{label}</span>
            <input type={type} value={value} onChange={e => onChange(e.target.value)}
                style={{ width: '100%', padding: '10px', border: '1px solid #ccc', borderRadius: 8 }} />
        </label>
    )
}
