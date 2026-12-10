'use client'

import { useEffect, useState } from 'react'
import { collection, onSnapshot } from 'firebase/firestore'
import { db } from '@/lib/firebase'
import { useAuth } from '@/context/AuthContext'
import AppLayout from '@/components/AppLayout'
import { Recipe } from '@/types/models'
import Link from 'next/link'

const CATEGORIES = ['Tutte', 'Antipasti', 'Primi', 'Secondi', 'Contorni', 'Dolci', 'Pizze', 'Zuppe', 'Altro']

function categoryEmoji(cat: string): string {
    const map: Record<string, string> = {
        'Antipasti': '🥗', 'Primi': '🍝', 'Secondi': '🍖', 'Contorni': '🥦',
        'Dolci': '🍰', 'Pizze': '🍕', 'Zuppe': '🍲', 'Altro': '🍽️',
    }
    return map[cat] ?? '🍽️'
}

function NutritionalBar({ index }: { index: number }) {
    const color = index >= 7 ? '#32632e' : index >= 4 ? '#e67e22' : '#e74c3c'
    return (
        <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
            <div style={{
                height: 4, borderRadius: 99,
                width: `${Math.min(index * 10, 100)}%`,
                background: color,
                minWidth: 4,
                transition: 'width 0.3s ease',
            }} />
            <span style={{ fontSize: '0.75rem', color: 'var(--color-on-surface-variant)', whiteSpace: 'nowrap' }}>
                {index}/10
            </span>
        </div>
    )
}

export default function RecipesPage() {
    const { familyId } = useAuth()
    const [recipes, setRecipes] = useState<Recipe[]>([])
    const [loading, setLoading] = useState(true)
    const [search, setSearch] = useState('')
    const [selectedCategory, setSelectedCategory] = useState('Tutte')

    useEffect(() => {
        if (!familyId) return
        const ref = collection(db, 'families', familyId, 'recipes')
        const unsub = onSnapshot(ref, snap => {
            setRecipes(snap.docs.map(d => ({ ...d.data(), id: d.id } as Recipe)))
            setLoading(false)
        })
        return () => unsub()
    }, [familyId])

    const filtered = recipes.filter(r =>
        (selectedCategory === 'Tutte' || r.category === selectedCategory) &&
        (search === '' || r.name.toLowerCase().includes(search.toLowerCase()) ||
            r.ingredients.some(i => i.name.toLowerCase().includes(search.toLowerCase())))
    ).sort((a, b) => a.name.localeCompare(b.name, 'it'))

    const usedCategories = ['Tutte', ...CATEGORIES.filter(c => c !== 'Tutte' && recipes.some(r => r.category === c))]

    return (
        <AppLayout>
            <div className="page-header" style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between' }}>
                <div>
                    <h1 className="page-title">Ricette</h1>
                    <p className="page-subtitle">{recipes.length} ricette nel ricettario</p>
                </div>
                <Link href="/recipes/import" className="btn btn-primary" style={{ padding: '8px 16px', borderRadius: 99, display: 'flex', alignItems: 'center', gap: 6, textDecoration: 'none' }}>
                    <span style={{ fontSize: 18 }}>+</span> Importa
                </Link>
            </div>

            {/* Search */}
            <div className="search-bar" style={{ marginBottom: 16, maxWidth: 520 }}>
                <span className="search-icon">🔍</span>
                <input
                    placeholder="Cerca ricette o ingredienti..."
                    value={search}
                    onChange={e => setSearch(e.target.value)}
                />
            </div>

            {/* Category filters */}
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 24 }}>
                {usedCategories.map(cat => (
                    <button
                        key={cat}
                        className={`chip ${selectedCategory === cat ? 'chip-primary' : ''}`}
                        style={{ cursor: 'pointer', padding: '6px 14px', fontSize: '0.875rem' }}
                        onClick={() => setSelectedCategory(cat)}
                    >
                        {cat !== 'Tutte' ? `${categoryEmoji(cat)} ` : ''}{cat}
                    </button>
                ))}
            </div>

            {loading ? (
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))', gap: 20 }}>
                    {[1, 2, 3, 4, 5, 6].map(i => (
                        <div key={i} className="skeleton" style={{ height: 280, borderRadius: 24 }} />
                    ))}
                </div>
            ) : filtered.length === 0 ? (
                <div className="empty-state">
                    <div className="empty-icon">📖</div>
                    <h3>{search ? 'Nessun risultato' : 'Nessuna ricetta'}</h3>
                    <p>{search ? `Nessuna ricetta trovata per "${search}"` : 'Le ricette salvate sull\'app Android appariranno qui'}</p>
                </div>
            ) : (
                <div className="recipe-grid">
                    {filtered.map(recipe => (
                        <Link key={recipe.id} href={`/recipes/${recipe.id}`} style={{ textDecoration: 'none' }}>
                            <div className="recipe-card">
                                <div className="recipe-card-image">
                                    {recipe.imageUrl
                                        ? <img src={recipe.imageUrl} alt={recipe.name} />
                                        : categoryEmoji(recipe.category)}
                                </div>
                                <div className="recipe-card-body">
                                    <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 6 }}>
                                        <span className="chip chip-primary" style={{ fontSize: '0.75rem' }}>
                                            {recipe.category}
                                        </span>
                                        {recipe.rating > 0 && (
                                            <span style={{ fontSize: '0.8125rem', color: '#e67e22', fontWeight: 600 }}>
                                                {'⭐'.repeat(Math.min(recipe.rating, 5))}
                                            </span>
                                        )}
                                    </div>
                                    <h3 className="recipe-card-title">{recipe.name}</h3>
                                    <div className="recipe-card-meta">
                                        <span>👤 {recipe.servings} porz.</span>
                                        {recipe.prepTimeMinutes > 0 && <span>⏱️ {recipe.prepTimeMinutes} min</span>}
                                        {recipe.calories > 0 && <span>🔥 {recipe.calories} kcal</span>}
                                    </div>
                                    {recipe.nutritionalIndex > 0 && (
                                        <div style={{ marginTop: 10 }}>
                                            <NutritionalBar index={recipe.nutritionalIndex} />
                                        </div>
                                    )}
                                </div>
                            </div>
                        </Link>
                    ))}
                </div>
            )}
        </AppLayout>
    )
}
