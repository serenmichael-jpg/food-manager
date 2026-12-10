'use client'

import { useEffect, useState, useRef } from 'react'
import { doc, getDoc, setDoc, deleteDoc } from 'firebase/firestore'
import { db } from '@/lib/firebase'
import { useAuth } from '@/context/AuthContext'
import AppLayout from '@/components/AppLayout'
import { Recipe, RecipeIngredient } from '@/types/models'
import { useRouter, useParams } from 'next/navigation'
import toast from 'react-hot-toast'
import { collection, addDoc } from 'firebase/firestore'

const CATEGORIES = ['Antipasti', 'Primi', 'Secondi', 'Contorni', 'Dolci', 'Pizze', 'Zuppe', 'Altro']

function categoryEmoji(cat: string): string {
    const map: Record<string, string> = {
        'Antipasti': '🥗', 'Primi': '🍝', 'Secondi': '🍖', 'Contorni': '🥦',
        'Dolci': '🍰', 'Pizze': '🍕', 'Zuppe': '🍲', 'Altro': '🍽️',
    }
    return map[cat] ?? '🍽️'
}

function NutritionCard({ label, value, unit, color }: { label: string; value: string | number; unit: string; color?: string }) {
    return (
        <div className="nutrition-stat">
            <div className="nutrition-stat-value" style={color ? { color } : {}}>
                {value}<span style={{ fontSize: '0.75rem', fontWeight: 400 }}>{unit}</span>
            </div>
            <div className="nutrition-stat-label">{label}</div>
        </div>
    )
}

function scaleQty(quantityStr: string, origServings: number, newServings: number): string {
    if (!quantityStr || origServings === 0 || origServings === newServings) return quantityStr
    const normalized = quantityStr.replace(',', '.')
    const num = parseFloat(normalized)
    if (isNaN(num)) return quantityStr
    const scaled = num * newServings / origServings
    const rounded = Math.round(scaled * 10) / 10
    return rounded === Math.floor(rounded) ? String(Math.floor(rounded)) : String(rounded).replace('.', ',')
}

export default function RecipeDetailPage() {
    const params = useParams()
    const id = params.id as string
    const { familyId, user } = useAuth()
    const router = useRouter()

    const [recipe, setRecipe] = useState<Recipe | null>(null)
    const [loading, setLoading] = useState(true)
    const [addingToCart, setAddingToCart] = useState(false)
    const [isEditMode, setIsEditMode] = useState(false)
    const [showDeleteConfirm, setShowDeleteConfirm] = useState(false)
    const [showMenu, setShowMenu] = useState(false)
    const [saving, setSaving] = useState(false)
    const menuRef = useRef<HTMLDivElement>(null)

    // Scaled servings (view mode)
    const [displayedServings, setDisplayedServings] = useState(2)

    // Edit form fields
    const [editName, setEditName] = useState('')
    const [editCategory, setEditCategory] = useState('Altro')
    const [editServings, setEditServings] = useState('2')
    const [editPrepTime, setEditPrepTime] = useState('')
    const [editInstructions, setEditInstructions] = useState('')
    const [editIngredients, setEditIngredients] = useState<RecipeIngredient[]>([])
    const [editRating, setEditRating] = useState(0)
    const [editCalories, setEditCalories] = useState('')
    const [editCarbs, setEditCarbs] = useState('')
    const [editFats, setEditFats] = useState('')
    const [editProteins, setEditProteins] = useState('')
    const [editNutritionalIndex, setEditNutritionalIndex] = useState(0)
    const [editImageUrl, setEditImageUrl] = useState('')

    useEffect(() => {
        if (!familyId || !id) return
        getDoc(doc(db, 'families', familyId, 'recipes', id)).then(snap => {
            if (snap.exists()) {
                const r = { ...snap.data() as Recipe, id: snap.id }
                setRecipe(r)
                setDisplayedServings(r.servings || 2)
                populateEditFields(r)
            }
            setLoading(false)
        })
    }, [familyId, id])

    // Close dropdown on outside click
    useEffect(() => {
        const handler = (e: MouseEvent) => {
            if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
                setShowMenu(false)
            }
        }
        document.addEventListener('mousedown', handler)
        return () => document.removeEventListener('mousedown', handler)
    }, [])

    function populateEditFields(r: Recipe) {
        setEditName(r.name)
        setEditCategory(r.category)
        setEditServings(String(r.servings ?? 2))
        setEditPrepTime(r.prepTimeMinutes > 0 ? String(r.prepTimeMinutes) : '')
        setEditInstructions(r.instructions)
        setEditIngredients(r.ingredients?.length ? r.ingredients : [])
        setEditRating(r.rating ?? 0)
        setEditCalories(r.calories > 0 ? String(r.calories) : '')
        setEditCarbs(r.carbohydrates > 0 ? String(r.carbohydrates) : '')
        setEditFats(r.fats > 0 ? String(r.fats) : '')
        setEditProteins(r.proteins > 0 ? String(r.proteins) : '')
        setEditNutritionalIndex(r.nutritionalIndex ?? 0)
        setEditImageUrl(r.imageUrl ?? '')
    }

    function enterEditMode() {
        if (recipe) populateEditFields(recipe)
        setIsEditMode(true)
        setShowMenu(false)
    }

    async function saveRecipe() {
        if (!familyId || !recipe || !user) return
        setSaving(true)
        try {
            const updated: Recipe = {
                ...recipe,
                name: editName.trim(),
                category: editCategory,
                servings: parseInt(editServings) || 2,
                prepTimeMinutes: parseInt(editPrepTime) || 0,
                instructions: editInstructions,
                ingredients: editIngredients.filter(i => i.name.trim()),
                rating: editRating,
                calories: parseInt(editCalories) || 0,
                carbohydrates: parseFloat(editCarbs.replace(',', '.')) || 0,
                fats: parseFloat(editFats.replace(',', '.')) || 0,
                proteins: parseFloat(editProteins.replace(',', '.')) || 0,
                nutritionalIndex: editNutritionalIndex,
                imageUrl: editImageUrl,
            }
            const { id: _id, ...data } = updated
            await setDoc(doc(db, 'families', familyId, 'recipes', recipe.id), data)
            setRecipe(updated)
            setDisplayedServings(updated.servings)
            setIsEditMode(false)
            toast.success('Ricetta salvata!')
        } catch {
            toast.error('Errore durante il salvataggio')
        } finally {
            setSaving(false)
        }
    }

    async function deleteRecipe() {
        if (!familyId || !recipe) return
        try {
            await deleteDoc(doc(db, 'families', familyId, 'recipes', recipe.id))
            toast.success('Ricetta eliminata')
            router.replace('/recipes')
        } catch {
            toast.error('Errore durante l\'eliminazione')
        }
    }

    const addAllToShoppingList = async () => {
        if (!recipe || !familyId || !user) return
        setAddingToCart(true)
        try {
            const origServings = recipe.servings || 2
            for (const ing of recipe.ingredients) {
                const scaledQty = scaleQty(ing.quantity, origServings, displayedServings)
                await addDoc(collection(db, 'families', familyId, 'shoppingList'), {
                    familyId,
                    name: ing.name,
                    quantity: `${scaledQty} ${ing.unit}`.trim(),
                    category: 'Altro',
                    checked: false,
                    archived: false,
                    addedBy: user.uid,
                    source: 'FROM_RECIPE',
                    recipeRef: recipe.id,
                    createdAt: Date.now(),
                })
            }
            toast.success(`${recipe.ingredients.length} ingredienti aggiunti alla lista!`)
        } catch {
            toast.error('Errore durante l\'aggiunta alla lista.')
        } finally {
            setAddingToCart(false)
        }
    }

    function updateIngredient(idx: number, field: keyof RecipeIngredient, value: string) {
        setEditIngredients(prev => prev.map((ing, i) => i === idx ? { ...ing, [field]: value } : ing))
    }

    function removeIngredient(idx: number) {
        setEditIngredients(prev => prev.filter((_, i) => i !== idx))
    }

    function addIngredient() {
        setEditIngredients(prev => [...prev, { name: '', quantity: '', unit: '' }])
    }

    if (loading) return (
        <AppLayout>
            <div style={{ display: 'flex', justifyContent: 'center', padding: '64px 0' }}>
                <div className="spinner" />
            </div>
        </AppLayout>
    )

    if (!recipe) return (
        <AppLayout>
            <div className="empty-state">
                <div className="empty-icon">😕</div>
                <h3>Ricetta non trovata</h3>
                <button className="btn btn-outline" onClick={() => router.back()}>← Torna indietro</button>
            </div>
        </AppLayout>
    )

    const indexColor = recipe.nutritionalIndex >= 7 ? '#32632e' : recipe.nutritionalIndex >= 4 ? '#e67e22' : '#e74c3c'
    const origServings = recipe.servings || 2

    // ─── EDIT MODE ────────────────────────────────────────────────────────────
    if (isEditMode) {
        return (
            <AppLayout>
                {/* Header */}
                <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 24 }}>
                    <button className="btn btn-ghost btn-sm" onClick={() => setIsEditMode(false)}>← Annulla</button>
                    <h1 style={{ flex: 1, fontSize: '1.25rem', fontWeight: 700 }}>Modifica Ricetta</h1>
                    <button className="btn btn-primary btn-sm" onClick={saveRecipe} disabled={saving || !editName.trim()}>
                        {saving ? 'Salvataggio...' : '✓ Salva'}
                    </button>
                </div>

                <div style={{ maxWidth: 720, display: 'flex', flexDirection: 'column', gap: 20 }}>
                    {/* Image */}
                    {editImageUrl && (
                        <div style={{ position: 'relative' }}>
                            <img src={editImageUrl} alt="Ricetta" style={{ width: '100%', height: 220, objectFit: 'cover', borderRadius: 16 }} />
                            <button className="btn btn-ghost btn-sm" onClick={() => setEditImageUrl('')}
                                style={{ position: 'absolute', top: 8, right: 8, background: 'rgba(0,0,0,.5)', color: 'white', borderRadius: 99 }}>
                                ✕ Rimuovi
                            </button>
                        </div>
                    )}
                    <div className="form-group">
                        <label className="label">URL immagine (opzionale)</label>
                        <input className="input" value={editImageUrl} onChange={e => setEditImageUrl(e.target.value)} placeholder="https://..." />
                    </div>

                    {/* Name */}
                    <div className="form-group">
                        <label className="label">Nome ricetta *</label>
                        <input className="input" value={editName} onChange={e => setEditName(e.target.value)} placeholder="es. Pasta al pomodoro" autoFocus />
                    </div>

                    {/* Category */}
                    <div className="form-group">
                        <label className="label">Categoria</label>
                        <select className="input" value={editCategory} onChange={e => setEditCategory(e.target.value)}
                            style={{ cursor: 'pointer' }}>
                            {CATEGORIES.map(c => <option key={c} value={c}>{c}</option>)}
                        </select>
                    </div>

                    {/* Servings + Prep time */}
                    <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 16 }}>
                        <div className="form-group">
                            <label className="label">Porzioni</label>
                            <input className="input" type="number" min={1} value={editServings} onChange={e => setEditServings(e.target.value)} />
                        </div>
                        <div className="form-group">
                            <label className="label">Tempo (minuti)</label>
                            <input className="input" type="number" min={0} value={editPrepTime} onChange={e => setEditPrepTime(e.target.value)} placeholder="0" />
                        </div>
                    </div>

                    {/* Rating */}
                    <div className="form-group">
                        <label className="label">Voto: <strong>{editRating}/10</strong></label>
                        <input type="range" min={0} max={10} step={1} value={editRating} onChange={e => setEditRating(Number(e.target.value))}
                            style={{ width: '100%', accentColor: 'var(--color-primary)' }} />
                    </div>

                    {/* Nutritional values */}
                    <div style={{ background: 'var(--color-surface)', borderRadius: 16, padding: 16, display: 'flex', flexDirection: 'column', gap: 12 }}>
                        <div style={{ fontWeight: 600, color: 'var(--color-primary)', marginBottom: 4 }}>Valori nutrizionali (per porzione)</div>
                        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 8 }}>
                            {[
                                { label: 'Kcal', val: editCalories, setter: setEditCalories, type: 'number' },
                                { label: 'Carbo (g)', val: editCarbs, setter: setEditCarbs, type: 'text' },
                                { label: 'Grassi (g)', val: editFats, setter: setEditFats, type: 'text' },
                                { label: 'Proteine (g)', val: editProteins, setter: setEditProteins, type: 'text' },
                            ].map(({ label, val, setter, type }) => (
                                <div key={label} className="form-group">
                                    <label className="label" style={{ fontSize: '0.75rem' }}>{label}</label>
                                    <input className="input" type={type} value={val} onChange={e => setter(e.target.value)}
                                        style={{ padding: '8px 10px', fontSize: '0.875rem' }} />
                                </div>
                            ))}
                        </div>
                        <div className="form-group">
                            <label className="label">Indice nutrizionale: <strong>{editNutritionalIndex}/10</strong></label>
                            <input type="range" min={0} max={10} step={1} value={editNutritionalIndex} onChange={e => setEditNutritionalIndex(Number(e.target.value))}
                                style={{ width: '100%', accentColor: 'var(--color-primary)' }} />
                        </div>
                    </div>

                    {/* Ingredients */}
                    <div>
                        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 12 }}>
                            <div style={{ fontWeight: 600, fontSize: '1.1rem' }}>Ingredienti</div>
                            <button className="btn btn-outline btn-sm" onClick={addIngredient}>+ Aggiungi</button>
                        </div>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                            {editIngredients.map((ing, idx) => (
                                <div key={idx} style={{ display: 'grid', gridTemplateColumns: '2fr 1fr 1fr auto', gap: 8, alignItems: 'center' }}>
                                    <input className="input" placeholder="Ingrediente" value={ing.name} onChange={e => updateIngredient(idx, 'name', e.target.value)}
                                        style={{ fontSize: '0.875rem', padding: '8px 10px' }} />
                                    <input className="input" placeholder="Qtà" value={ing.quantity} onChange={e => updateIngredient(idx, 'quantity', e.target.value)}
                                        style={{ fontSize: '0.875rem', padding: '8px 10px' }} />
                                    <input className="input" placeholder="Um" value={ing.unit} onChange={e => updateIngredient(idx, 'unit', e.target.value)}
                                        style={{ fontSize: '0.875rem', padding: '8px 10px' }} />
                                    <button className="btn btn-ghost btn-icon" onClick={() => removeIngredient(idx)}
                                        style={{ color: '#dc2626', flexShrink: 0 }}>✕</button>
                                </div>
                            ))}
                            {editIngredients.length === 0 && (
                                <div style={{ textAlign: 'center', color: 'var(--color-on-surface-variant)', padding: '16px 0', fontSize: '0.875rem' }}>
                                    Nessun ingrediente — clicca "Aggiungi"
                                </div>
                            )}
                        </div>
                    </div>

                    {/* Instructions */}
                    <div className="form-group">
                        <label className="label">Procedimento</label>
                        <textarea className="input" rows={8} value={editInstructions} onChange={e => setEditInstructions(e.target.value)}
                            placeholder="Scrivi le istruzioni passo per passo..."
                            style={{ resize: 'vertical', fontFamily: 'inherit' }} />
                    </div>

                    <button className="btn btn-primary" onClick={saveRecipe} disabled={saving || !editName.trim()}
                        style={{ borderRadius: 99 }}>
                        {saving ? 'Salvataggio...' : '✓ Salva Ricetta'}
                    </button>
                </div>
            </AppLayout>
        )
    }

    // ─── VIEW MODE ────────────────────────────────────────────────────────────
    return (
        <AppLayout>
            {/* Top bar */}
            <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 20 }}>
                <button className="btn btn-ghost btn-sm" onClick={() => router.back()}>← Ricette</button>
                <div style={{ flex: 1 }} />

                {/* Shopping cart */}
                <button
                    className="btn btn-secondary btn-sm"
                    onClick={addAllToShoppingList}
                    disabled={addingToCart || recipe.ingredients.length === 0}
                >
                    {addingToCart ? '...' : '🛒 Aggiungi alla lista'}
                </button>

                {/* 3-dot menu */}
                <div style={{ position: 'relative' }} ref={menuRef}>
                    <button
                        className="btn btn-ghost btn-icon"
                        onClick={() => setShowMenu(v => !v)}
                        style={{ fontSize: 20 }}
                        title="Opzioni"
                    >⋮</button>
                    {showMenu && (
                        <div style={{
                            position: 'absolute', right: 0, top: '110%', zIndex: 100,
                            background: 'var(--color-surface)', borderRadius: 12,
                            boxShadow: '0 4px 24px rgba(0,0,0,.15)', minWidth: 160,
                            overflow: 'hidden', border: '1px solid var(--color-outline-variant)'
                        }}>
                            <button
                                onClick={enterEditMode}
                                style={{ display: 'flex', alignItems: 'center', gap: 10, width: '100%', padding: '12px 16px', background: 'transparent', border: 'none', cursor: 'pointer', fontSize: '0.9rem' }}
                            >✏️ Modifica</button>
                            <button
                                onClick={() => { setShowDeleteConfirm(true); setShowMenu(false) }}
                                style={{ display: 'flex', alignItems: 'center', gap: 10, width: '100%', padding: '12px 16px', background: 'transparent', border: 'none', cursor: 'pointer', fontSize: '0.9rem', color: '#dc2626' }}
                            >🗑️ Elimina</button>
                        </div>
                    )}
                </div>
            </div>

            {/* Hero image */}
            <div className="detail-hero">
                {recipe.imageUrl
                    ? <img src={recipe.imageUrl} alt={recipe.name} />
                    : categoryEmoji(recipe.category)}
            </div>

            {/* Header */}
            <div className="detail-header">
                <div>
                    <div style={{ display: 'flex', gap: 8, marginBottom: 10, flexWrap: 'wrap' }}>
                        <span className="chip chip-primary">{recipe.category}</span>
                        {recipe.rating > 0 && (
                            <span className="chip" style={{ background: '#fff3e0', color: '#e67e22' }}>
                                ⭐ {recipe.rating}/10
                            </span>
                        )}
                        {recipe.usageCount > 0 && (
                            <span className="chip">📅 usata {recipe.usageCount}×</span>
                        )}
                    </div>
                    <h1 className="detail-title">{recipe.name}</h1>
                    {(recipe.authorNickname || recipe.authorName) && (
                        <p style={{ color: 'var(--color-on-surface-variant)', marginTop: 6, fontSize: '0.9rem' }}>
                            by {recipe.authorNickname || recipe.authorName}
                        </p>
                    )}
                </div>
            </div>

            {/* Servings scaler */}
            <div style={{ display: 'flex', alignItems: 'center', gap: 16, marginBottom: 20, flexWrap: 'wrap' }}>
                <div style={{
                    display: 'inline-flex', alignItems: 'center', gap: 12,
                    background: 'var(--color-surface)', borderRadius: 99, padding: '8px 16px',
                    border: '1px solid var(--color-outline-variant)'
                }}>
                    <button
                        onClick={() => setDisplayedServings(v => Math.max(1, v - 1))}
                        style={{ background: 'none', border: 'none', fontSize: 20, cursor: 'pointer', color: 'var(--color-primary)', width: 28, height: 28, lineHeight: 1 }}>−</button>
                    <div style={{ textAlign: 'center', minWidth: 80 }}>
                        <div style={{ fontSize: '0.75rem', color: 'var(--color-on-surface-variant)' }}>Porzioni</div>
                        <div style={{ fontWeight: 700, fontSize: '1.1rem' }}>{displayedServings}</div>
                    </div>
                    <button
                        onClick={() => setDisplayedServings(v => v + 1)}
                        style={{ background: 'none', border: 'none', fontSize: 20, cursor: 'pointer', color: 'var(--color-primary)', width: 28, height: 28, lineHeight: 1 }}>+</button>
                </div>
                {recipe.prepTimeMinutes > 0 && (
                    <span className="chip">⏱️ {recipe.prepTimeMinutes} min</span>
                )}
                {recipe.tags?.map(t => (
                    <span key={t} className="chip">#{t}</span>
                ))}
            </div>

            {/* Nutritional values */}
            {recipe.calories > 0 && (
                <div className="detail-section">
                    <h2 className="detail-section-title">Valori nutrizionali per porzione</h2>
                    <div className="nutrition-grid">
                        <NutritionCard label="Calorie" value={recipe.calories} unit=" kcal" color="var(--color-primary)" />
                        <NutritionCard label="Carboidrati" value={recipe.carbohydrates.toFixed(1)} unit="g" />
                        <NutritionCard label="Grassi" value={recipe.fats.toFixed(1)} unit="g" />
                        <NutritionCard label="Proteine" value={recipe.proteins.toFixed(1)} unit="g" />
                    </div>
                    {recipe.nutritionalIndex > 0 && (
                        <div style={{ marginTop: 12, display: 'flex', alignItems: 'center', gap: 10 }}>
                            <span style={{ fontSize: '0.875rem', color: 'var(--color-on-surface-variant)' }}>
                                Indice nutrizionale:
                            </span>
                            <div style={{
                                background: `linear-gradient(to right, ${indexColor} ${recipe.nutritionalIndex * 10}%, var(--color-outline) ${recipe.nutritionalIndex * 10}%)`,
                                height: 8, borderRadius: 99, flex: 1, maxWidth: 200,
                            }} />
                            <span style={{ fontWeight: 700, color: indexColor }}>{recipe.nutritionalIndex}/10</span>
                        </div>
                    )}
                </div>
            )}

            {/* Ingredients */}
            <div className="detail-section">
                <h2 className="detail-section-title">
                    Ingredienti ({recipe.ingredients.length})
                    {displayedServings !== origServings && (
                        <span style={{ fontWeight: 400, fontSize: '0.85rem', color: 'var(--color-primary)', marginLeft: 8 }}>
                            × {(displayedServings / origServings).toFixed(1)}
                        </span>
                    )}
                </h2>
                <div className="ingredient-list">
                    {recipe.ingredients.map((ing, i) => {
                        const scaledQty = scaleQty(ing.quantity, origServings, displayedServings)
                        const qtyText = [scaledQty, ing.unit].filter(Boolean).join(' ')
                        return (
                            <div key={i} className="ingredient-row">
                                {qtyText && <span className="ing-qty">{qtyText}</span>}
                                <span>{ing.name}</span>
                            </div>
                        )
                    })}
                </div>
            </div>

            {/* Instructions */}
            {recipe.instructions && (
                <div className="detail-section">
                    <h2 className="detail-section-title">Procedimento</h2>
                    <div className="instructions-text">{recipe.instructions}</div>
                </div>
            )}

            {/* Delete confirm modal */}
            {showDeleteConfirm && (
                <div className="modal-overlay" onClick={() => setShowDeleteConfirm(false)}>
                    <div className="modal" onClick={e => e.stopPropagation()}>
                        <h2 className="modal-title">Elimina ricetta</h2>
                        <p style={{ color: 'var(--color-on-surface-variant)', marginBottom: 20 }}>
                            Sei sicuro di voler eliminare <strong>"{recipe.name}"</strong>? L'operazione è irreversibile.
                        </p>
                        <div className="modal-actions">
                            <button className="btn btn-outline" onClick={() => setShowDeleteConfirm(false)}>Annulla</button>
                            <button
                                className="btn"
                                onClick={deleteRecipe}
                                style={{ background: '#dc2626', color: 'white' }}
                            >🗑️ Elimina</button>
                        </div>
                    </div>
                </div>
            )}
        </AppLayout>
    )
}
