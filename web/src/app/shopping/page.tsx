'use client'

import { useEffect, useState } from 'react'
import { collection, onSnapshot, doc, updateDoc, deleteDoc, addDoc } from 'firebase/firestore'
import { db } from '@/lib/firebase'
import { useAuth } from '@/context/AuthContext'
import AppLayout from '@/components/AppLayout'
import { ShoppingItem } from '@/types/models'
import toast from 'react-hot-toast'

type SortOption = 'DEFAULT' | 'ALPHA_ASC' | 'ALPHA_DESC'

export default function ShoppingPage() {
    const { familyId, user } = useAuth()
    const [items, setItems] = useState<ShoppingItem[]>([])
    const [loading, setLoading] = useState(true)
    const [searchQuery, setSearchQuery] = useState('')
    const [sortOption, setSortOption] = useState<SortOption>('DEFAULT')
    const [showSortMenu, setShowSortMenu] = useState(false)

    // Add modal
    const [showAddModal, setShowAddModal] = useState(false)
    const [newName, setNewName] = useState('')
    const [newQty, setNewQty] = useState('')

    // Edit modal
    const [editItem, setEditItem] = useState<ShoppingItem | null>(null)
    const [editName, setEditName] = useState('')
    const [editQty, setEditQty] = useState('')

    // Readd modal (from archived)
    const [readdItem, setReaddItem] = useState<ShoppingItem | null>(null)
    const [readdQty, setReaddQty] = useState('')

    useEffect(() => {
        if (!familyId) return
        const ref = collection(db, 'families', familyId, 'shoppingList')
        const unsubscribe = onSnapshot(ref, snap => {
            const list = snap.docs.map(d => ({ ...d.data(), id: d.id } as ShoppingItem))
            setItems(list)
            setLoading(false)
        })
        return () => unsubscribe()
    }, [familyId])

    function sortItems(list: ShoppingItem[]): ShoppingItem[] {
        if (sortOption === 'ALPHA_ASC') return [...list].sort((a, b) => a.name.localeCompare(b.name, 'it'))
        if (sortOption === 'ALPHA_DESC') return [...list].sort((a, b) => b.name.localeCompare(a.name, 'it'))
        // DEFAULT: unchecked first
        return [...list].sort((a, b) => (a.checked === b.checked ? 0 : a.checked ? 1 : -1))
    }

    const activeItems = sortItems(
        items.filter(i => !i.archived && (searchQuery === '' || i.name.toLowerCase().includes(searchQuery.toLowerCase())))
    )

    const archivedItems = items
        .filter(i => i.archived && (searchQuery === '' || i.name.toLowerCase().includes(searchQuery.toLowerCase())))
        .sort((a, b) => b.createdAt - a.createdAt)

    const toggleItem = async (item: ShoppingItem) => {
        if (!familyId) return
        await updateDoc(doc(db, 'families', familyId, 'shoppingList', item.id), {
            checked: !item.checked,
        })
    }

    const archiveItem = async (item: ShoppingItem) => {
        if (!familyId) return
        await updateDoc(doc(db, 'families', familyId, 'shoppingList', item.id), {
            archived: true, checked: false, quantity: '',
        })
        toast.success(`"${item.name}" archiviato`)
    }

    const deleteItem = async (item: ShoppingItem) => {
        if (!familyId) return
        await deleteDoc(doc(db, 'families', familyId, 'shoppingList', item.id))
        toast.success('Articolo eliminato')
    }

    const addItem = async () => {
        if (!familyId || !user || !newName.trim()) return
        await addDoc(collection(db, 'families', familyId, 'shoppingList'), {
            familyId,
            name: newName.trim(),
            quantity: newQty.trim(),
            category: 'Altro',
            checked: false,
            archived: false,
            addedBy: user.uid,
            source: 'MANUAL',
            recipeRef: '',
            createdAt: Date.now(),
        })
        setNewName('')
        setNewQty('')
        setShowAddModal(false)
        toast.success('Articolo aggiunto!')
    }

    const saveEditItem = async () => {
        if (!familyId || !editItem || !editName.trim()) return
        await updateDoc(doc(db, 'families', familyId, 'shoppingList', editItem.id), {
            name: editName.trim(),
            quantity: editQty.trim(),
        })
        setEditItem(null)
        toast.success('Articolo modificato')
    }

    const readdArchivedItem = async () => {
        if (!familyId || !readdItem) return
        await updateDoc(doc(db, 'families', familyId, 'shoppingList', readdItem.id), {
            archived: false,
            checked: false,
            quantity: readdQty.trim() || readdItem.quantity,
        })
        setReaddItem(null)
        toast.success(`"${readdItem.name}" reinserito in lista!`)
    }

    const clearChecked = async () => {
        if (!familyId) return
        const checked = activeItems.filter(i => i.checked)
        for (const item of checked) {
            await updateDoc(doc(db, 'families', familyId, 'shoppingList', item.id), {
                archived: true, checked: false, quantity: '',
            })
        }
        toast.success(`${checked.length} articoli archiviati`)
    }

    const openEdit = (item: ShoppingItem) => {
        setEditItem(item)
        setEditName(item.name)
        setEditQty(item.quantity)
    }

    const openReadd = (item: ShoppingItem) => {
        setReaddItem(item)
        setReaddQty('')
    }

    return (
        <AppLayout>
            <div className="page-header" style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', gap: 16 }}>
                <div>
                    <h1 className="page-title">Lista della Spesa</h1>
                    <p className="page-subtitle">{activeItems.filter(i => !i.checked).length} articoli da acquistare</p>
                </div>
                <div style={{ display: 'flex', gap: 10, flexShrink: 0, flexWrap: 'wrap', justifyContent: 'flex-end' }}>
                    {activeItems.some(i => i.checked) && (
                        <button className="btn btn-outline btn-sm" onClick={clearChecked}>
                            🗂️ Archivia spuntati
                        </button>
                    )}
                    {/* Sort button */}
                    <div style={{ position: 'relative' }}>
                        <button className="btn btn-outline btn-sm" onClick={() => setShowSortMenu(v => !v)}>
                            ↕ {sortOption === 'ALPHA_ASC' ? 'A-Z' : sortOption === 'ALPHA_DESC' ? 'Z-A' : 'Ordine'}
                        </button>
                        {showSortMenu && (
                            <div style={{
                                position: 'absolute', right: 0, top: '110%', zIndex: 100,
                                background: 'var(--color-surface)', borderRadius: 12,
                                boxShadow: '0 4px 24px rgba(0,0,0,.15)', minWidth: 140,
                                overflow: 'hidden', border: '1px solid var(--color-outline-variant)'
                            }}>
                                {(['DEFAULT', 'ALPHA_ASC', 'ALPHA_DESC'] as SortOption[]).map(opt => (
                                    <button key={opt} onClick={() => { setSortOption(opt); setShowSortMenu(false) }}
                                        style={{
                                            display: 'block', width: '100%', padding: '10px 16px', textAlign: 'left',
                                            background: sortOption === opt ? 'var(--color-primary-container)' : 'transparent',
                                            border: 'none', cursor: 'pointer', fontSize: '0.875rem',
                                            fontWeight: sortOption === opt ? 600 : 400
                                        }}>
                                        {opt === 'DEFAULT' ? 'Predefinito' : opt === 'ALPHA_ASC' ? 'A → Z' : 'Z → A'}
                                    </button>
                                ))}
                            </div>
                        )}
                    </div>
                    <button className="btn btn-primary btn-sm" onClick={() => setShowAddModal(true)}>
                        + Aggiungi
                    </button>
                </div>
            </div>

            {/* Search */}
            <div className="search-bar" style={{ marginBottom: 20, maxWidth: 480 }}>
                <span className="search-icon">🔍</span>
                <input
                    placeholder="Cerca articolo..."
                    value={searchQuery}
                    onChange={e => setSearchQuery(e.target.value)}
                />
            </div>

            {loading ? (
                <div style={{ display: 'flex', justifyContent: 'center', padding: '64px 0' }}>
                    <div className="spinner" />
                </div>
            ) : (
                <div style={{ display: 'flex', flexDirection: 'column', gap: 8, maxWidth: 640 }}>
                    {activeItems.length === 0 && archivedItems.length === 0 && (
                        <div className="empty-state">
                            <div className="empty-icon">🛒</div>
                            <h3>Lista vuota</h3>
                            <p>Aggiungi articoli premendo il pulsante in alto</p>
                        </div>
                    )}

                    {activeItems.map(item => (
                        <div
                            key={`${item.id}_${item.checked}`}
                            className={`shopping-item ${item.checked ? 'checked' : ''}`}
                            onClick={() => toggleItem(item)}
                        >
                            <div className={`shopping-item-checkbox ${item.checked ? 'checked' : ''}`}>
                                {item.checked && '✓'}
                            </div>
                            <div style={{ flex: 1 }}>
                                <span className={`shopping-item-name ${item.checked ? 'strikethrough' : ''}`}>
                                    {item.name}
                                </span>
                                {item.quantity && (
                                    <div style={{ fontSize: '0.8125rem', color: 'var(--color-on-surface-variant)', marginTop: 2 }}>
                                        {item.quantity}
                                    </div>
                                )}
                            </div>
                            {/* Edit button */}
                            <button
                                className="btn btn-ghost btn-icon"
                                onClick={e => { e.stopPropagation(); openEdit(item) }}
                                title="Modifica"
                                style={{ fontSize: 15, opacity: 0.6 }}
                            >✏️</button>
                            {/* Archive button */}
                            <button
                                className="btn btn-ghost btn-icon"
                                onClick={e => { e.stopPropagation(); archiveItem(item) }}
                                title="Archivia"
                                style={{ fontSize: 16, opacity: 0.6 }}
                            >✕</button>
                        </div>
                    ))}

                    {archivedItems.length > 0 && (
                        <>
                            <div className="divider" style={{ marginTop: 20, marginBottom: 8 }}>
                                <span>Articoli archiviati</span>
                            </div>
                            {archivedItems.map(item => (
                                <div key={item.id} className="shopping-item archived"
                                    style={{ cursor: 'pointer' }}
                                    onClick={() => openReadd(item)}
                                    title="Clicca per reinserire in lista"
                                >
                                    <span style={{ fontSize: 20 }}>🗂️</span>
                                    <div style={{ flex: 1 }}>
                                        <span className="shopping-item-name" style={{ color: 'var(--color-on-error-container)' }}>
                                            {item.name}
                                        </span>
                                        <div style={{ fontSize: '0.75rem', color: 'var(--color-on-surface-variant)', marginTop: 2 }}>
                                            Clicca per reinserire
                                        </div>
                                    </div>
                                    <button
                                        className="btn btn-ghost btn-icon"
                                        onClick={e => { e.stopPropagation(); deleteItem(item) }}
                                        title="Elimina definitivamente"
                                        style={{ fontSize: 16 }}
                                    >🗑️</button>
                                </div>
                            ))}
                        </>
                    )}
                </div>
            )}

            {/* ── ADD MODAL ── */}
            {showAddModal && (
                <div className="modal-overlay" onClick={() => setShowAddModal(false)}>
                    <div className="modal" onClick={e => e.stopPropagation()}>
                        <h2 className="modal-title">Aggiungi articolo</h2>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
                            <div className="form-group">
                                <label className="label">Nome articolo *</label>
                                <input
                                    className="input"
                                    placeholder="es. Latte"
                                    value={newName}
                                    onChange={e => setNewName(e.target.value)}
                                    autoFocus
                                    onKeyDown={e => e.key === 'Enter' && addItem()}
                                />
                            </div>
                            <div className="form-group">
                                <label className="label">Quantità (opzionale)</label>
                                <input
                                    className="input"
                                    placeholder="es. 500g, 2 bottiglie"
                                    value={newQty}
                                    onChange={e => setNewQty(e.target.value)}
                                    onKeyDown={e => e.key === 'Enter' && addItem()}
                                />
                            </div>
                        </div>
                        <div className="modal-actions">
                            <button className="btn btn-outline" onClick={() => setShowAddModal(false)}>Annulla</button>
                            <button className="btn btn-primary" onClick={addItem} disabled={!newName.trim()}>
                                Aggiungi
                            </button>
                        </div>
                    </div>
                </div>
            )}

            {/* ── EDIT MODAL ── */}
            {editItem && (
                <div className="modal-overlay" onClick={() => setEditItem(null)}>
                    <div className="modal" onClick={e => e.stopPropagation()}>
                        <h2 className="modal-title">Modifica articolo</h2>
                        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
                            <div className="form-group">
                                <label className="label">Nome articolo *</label>
                                <input
                                    className="input"
                                    value={editName}
                                    onChange={e => setEditName(e.target.value)}
                                    autoFocus
                                    onKeyDown={e => e.key === 'Enter' && saveEditItem()}
                                />
                            </div>
                            <div className="form-group">
                                <label className="label">Quantità</label>
                                <input
                                    className="input"
                                    placeholder="es. 500g"
                                    value={editQty}
                                    onChange={e => setEditQty(e.target.value)}
                                    onKeyDown={e => e.key === 'Enter' && saveEditItem()}
                                />
                            </div>
                        </div>
                        <div className="modal-actions">
                            <button className="btn btn-outline" onClick={() => setEditItem(null)}>Annulla</button>
                            <button className="btn btn-primary" onClick={saveEditItem} disabled={!editName.trim()}>
                                Salva
                            </button>
                        </div>
                    </div>
                </div>
            )}

            {/* ── READD ARCHIVED MODAL ── */}
            {readdItem && (
                <div className="modal-overlay" onClick={() => setReaddItem(null)}>
                    <div className="modal" onClick={e => e.stopPropagation()}>
                        <h2 className="modal-title">Reinserisci in lista</h2>
                        <p style={{ color: 'var(--color-on-surface-variant)', marginBottom: 16 }}>
                            Articolo: <strong>{readdItem.name}</strong>
                        </p>
                        <div className="form-group">
                            <label className="label">Nuova quantità (opzionale)</label>
                            <input
                                className="input"
                                placeholder="es. 500g, 2 bottiglie"
                                value={readdQty}
                                onChange={e => setReaddQty(e.target.value)}
                                autoFocus
                                onKeyDown={e => e.key === 'Enter' && readdArchivedItem()}
                            />
                        </div>
                        <div className="modal-actions">
                            <button className="btn btn-outline" onClick={() => setReaddItem(null)}>Annulla</button>
                            <button className="btn btn-primary" onClick={readdArchivedItem}>
                                ↩ Reinserisci
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </AppLayout>
    )
}
