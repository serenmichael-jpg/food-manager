'use client'

import { useEffect, useState, useRef } from 'react'
import { collection, onSnapshot, doc, updateDoc } from 'firebase/firestore'
import { db } from '@/lib/firebase'
import { useAuth } from '@/context/AuthContext'
import AppLayout from '@/components/AppLayout'
import toast from 'react-hot-toast'
import Link from 'next/link'
import { addDoc } from 'firebase/firestore'

// ─── Types ───────────────────────────────────────────────────────────────────

interface MealSlot {
    recipeId: string
    recipeName: string
    servings?: number
}

interface WeeklyPlan {
    id: string
    familyId: string
    weekNumber: number
    year: number
    status: string

    // Flags per abilitazione pasti (salvate nel documento Firestore)
    breakfastEnabled: boolean
    snackEnabled: boolean
    lunchEnabled: boolean
    dinnerEnabled: boolean

    // Legacy (retrocompatibilità): map data → MealSlot
    breakfastSlots: Record<string, MealSlot>
    snackSlots: Record<string, MealSlot>
    lunchSlots: Record<string, MealSlot>
    dinnerSlots: Record<string, MealSlot>

    // Nuove (array per giorno): map data → MealSlot[]
    breakfastList: Record<string, MealSlot[]>
    snackList: Record<string, MealSlot[]>
    lunchList: Record<string, MealSlot[]>
    dinnerList: Record<string, MealSlot[]>
}

interface Recipe {
    id: string
    name: string
}

// ─── Week utilities (mirrors Android WeekFields.of(DayOfWeek.of(fday), 4)) ───

/** Read firstDayOfWeek from localStorage (1=Mon...7=Sun). Returns 1 if not set. */
function getFirstDayOfWeek(): number {
    try {
        const raw = localStorage.getItem('foodmanager_settings')
        if (raw) return JSON.parse(raw).firstDayOfWeek ?? 1
    } catch { /* ignore */ }
    return 1
}

/**
 * Convert Android firstDayOfWeek (1=Mon...7=Sun) to JS getUTCDay() (0=Sun,1=Mon...6=Sat)
 */
function toJsDay(fday: number): number {
    return fday === 7 ? 0 : fday
}

/**
 * Get the pivot day JS index = (firstDayJS + 3) % 7.
 * For Mon (1): Thu (4). For Sun (0): Wed (3). Mirrors Java minimalDaysInFirstWeek=4.
 */
function pivotDayJS(firstDayJS: number): number {
    return (firstDayJS + 3) % 7
}

/** Get the start date (UTC midnight) of week 1 for a given year + firstDayJS */
function getWeek1Start(year: number, firstDayJS: number): Date {
    const pivot = pivotDayJS(firstDayJS)
    const jan1 = new Date(Date.UTC(year, 0, 1))
    const jan1Day = jan1.getUTCDay()
    const daysToFirstPivot = (pivot - jan1Day + 7) % 7
    const firstPivotDate = new Date(Date.UTC(year, 0, 1 + daysToFirstPivot))
    return new Date(firstPivotDate.getTime() - 3 * 86400000)
}

/**
 * Returns { year, week } for today using the given firstDayOfWeek.
 * Mirrors Android: WeekFields.of(DayOfWeek.of(fday), 4)
 */
function getCurrentWeek(fday: number): { year: number; week: number } {
    const firstDayJS = toJsDay(fday)
    const pivot = pivotDayJS(firstDayJS)

    const today = new Date()
    today.setUTCHours(0, 0, 0, 0)
    const todayDayJS = today.getUTCDay()

    // Find start of current week
    const daysBack = (todayDayJS - firstDayJS + 7) % 7
    const weekStart = new Date(today.getTime() - daysBack * 86400000)

    // The pivot day of this week determines the year
    const pivotDate = new Date(weekStart.getTime() + 3 * 86400000)
    const pivotYear = pivotDate.getUTCFullYear()

    const week1Start = getWeek1Start(pivotYear, firstDayJS)
    const weekNumber = Math.round((weekStart.getTime() - week1Start.getTime()) / (7 * 86400000)) + 1
    return { year: pivotYear, week: weekNumber }
}

/** Returns 7 yyyy-MM-dd strings for a given year+week, accounting for firstDayOfWeek. */
function getDatesOfWeek(year: number, weekNumber: number, fday: number = 1): string[] {
    const firstDayJS = toJsDay(fday)
    const week1Start = getWeek1Start(year, firstDayJS)
    const targetStart = new Date(week1Start.getTime() + (weekNumber - 1) * 7 * 86400000)
    return Array.from({ length: 7 }, (_, i) => {
        const d = new Date(targetStart.getTime() + i * 86400000)
        return [
            d.getUTCFullYear(),
            String(d.getUTCMonth() + 1).padStart(2, '0'),
            String(d.getUTCDate()).padStart(2, '0'),
        ].join('-')
    })
}

/** Extracts { year, weekNumber } from plan, from id or fields */
function getYearWeek(plan: WeeklyPlan): { year: number; week: number } | null {
    if (plan.year && plan.weekNumber) return { year: plan.year, week: plan.weekNumber }
    const m = plan.id.match(/_(\d{4})-?W(\d+)/i)
    if (m) return { year: parseInt(m[1]), week: parseInt(m[2]) }
    return null
}

/**
 * Collect all date keys present in any slot map for a plan.
 * Used for accurate date-based matching instead of calculating week numbers.
 */
function getAllPlanDates(plan: WeeklyPlan): string[] {
    const dates = new Set<string>()
    const addKeys = (map: Record<string, any> | undefined) => {
        if (!map) return
        Object.keys(map).forEach(k => { if (/^\d{4}-\d{2}-\d{2}$/.test(k)) dates.add(k) })
    }
    addKeys(plan.lunchList); addKeys(plan.dinnerList)
    addKeys(plan.breakfastList); addKeys(plan.snackList)
    addKeys(plan.lunchSlots); addKeys(plan.dinnerSlots)
    addKeys(plan.breakfastSlots); addKeys(plan.snackSlots)
    return Array.from(dates).sort()
}

/** Check if today's local date is within the actual string dates of this plan */
function getDynamicStatus(plan: WeeklyPlan, fday: number = 1): 'PAST' | 'CURRENT' | 'PLANNING' {
    const storedDates = getAllPlanDates(plan)

    // If the plan has no data, fallback to year/week comparison
    if (storedDates.length === 0) {
        const yw = getYearWeek(plan)
        if (!yw) return plan.status as any
        const { year: cy, week: cw } = getCurrentWeek(fday)
        if (yw.year < cy || (yw.year === cy && yw.week < cw)) return 'PAST'
        if (yw.year === cy && yw.week === cw) return 'CURRENT'
        return 'PLANNING'
    }

    const d = new Date()
    const todayStr = [
        d.getFullYear(),
        String(d.getMonth() + 1).padStart(2, '0'),
        String(d.getDate()).padStart(2, '0'),
    ].join('-')

    const first = storedDates[0]
    const last = storedDates[storedDates.length - 1]

    if (todayStr >= first && todayStr <= last) return 'CURRENT'
    if (todayStr < first) return 'PLANNING'
    return 'PAST'
}

function getPlanLabel(plan: WeeklyPlan, fday: number = 1): string {
    const status = getDynamicStatus(plan, fday)
    const storedDates = getAllPlanDates(plan)
    let rangeLabel = ''

    if (storedDates.length > 0) {
        const first = formatDate(storedDates[0])
        const last = formatDate(storedDates[storedDates.length - 1])
        rangeLabel = `(${first.day} ${first.month} - ${last.day} ${last.month})`
    } else {
        const yw = getYearWeek(plan)
        if (yw) rangeLabel = `(W${yw.week})`
    }

    if (status === 'CURRENT') return `Corrente ${rangeLabel}`
    if (status === 'PLANNING') return `Prossima ${rangeLabel}`
    return `Storico ${rangeLabel}`
}

const DAYS_SHORT = ['Lun', 'Mar', 'Mer', 'Gio', 'Ven', 'Sab', 'Dom']
const MONTHS_SHORT = ['Gen', 'Feb', 'Mar', 'Apr', 'Mag', 'Giu', 'Lug', 'Ago', 'Set', 'Ott', 'Nov', 'Dic']

function formatDate(ymd: string): { day: string; month: string; dayOfWeek: string } {
    const parts = ymd.split('-')
    if (parts.length !== 3) return { day: ymd, month: '', dayOfWeek: '' }
    const [y, m, d] = parts.map(Number)
    const date = new Date(Date.UTC(y, m - 1, d))
    return {
        day: String(d),
        month: MONTHS_SHORT[m - 1],
        dayOfWeek: DAYS_SHORT[date.getUTCDay() === 0 ? 6 : date.getUTCDay() - 1],
    }
}

/** getMealsFor mirrors the Kotlin `WeeklyPlan.getMealsFor()` method exactly */
function getMealsFor(plan: WeeklyPlan, mealType: string, date: string): MealSlot[] {
    let legacy: MealSlot | undefined
    let newList: MealSlot[] = []

    if (mealType === 'breakfast') {
        legacy = plan.breakfastSlots?.[date]
        newList = plan.breakfastList?.[date] ?? []
    } else if (mealType === 'snack') {
        legacy = plan.snackSlots?.[date]
        newList = plan.snackList?.[date] ?? []
    } else if (mealType === 'lunch') {
        legacy = plan.lunchSlots?.[date]
        newList = plan.lunchList?.[date] ?? []
    } else if (mealType === 'dinner') {
        legacy = plan.dinnerSlots?.[date]
        newList = plan.dinnerList?.[date] ?? []
    }

    if (legacy && !newList.some(s => s.recipeId === legacy!.recipeId && s.recipeName === legacy!.recipeName)) {
        return [legacy, ...newList]
    }
    return newList
}

/** Returns the Firestore field name for a meal type */
function mealTypeToListField(mealType: string): string {
    switch (mealType) {
        case 'breakfast': return 'breakfastList'
        case 'snack': return 'snackList'
        case 'lunch': return 'lunchList'
        case 'dinner': return 'dinnerList'
        default: return 'lunchList'
    }
}

// ─── Component ───────────────────────────────────────────────────────────────

export default function MenuPage() {
    const { familyId, user } = useAuth()
    const [plans, setPlans] = useState<WeeklyPlan[]>([])
    const [selectedPlanId, setSelectedPlanId] = useState<string | null>(null)
    const [loading, setLoading] = useState(true)
    const [exporting, setExporting] = useState(false)
    const [fday, setFday] = useState(1) // firstDayOfWeek, read from localStorage
    const [recipes, setRecipes] = useState<Recipe[]>([])

    // Read firstDayOfWeek from localStorage on mount
    useEffect(() => {
        setFday(getFirstDayOfWeek())
        // Also update when storage changes (e.g. settings page saves)
        const onStorage = () => setFday(getFirstDayOfWeek())
        window.addEventListener('storage', onStorage)
        return () => window.removeEventListener('storage', onStorage)
    }, [])

    // Load weekly plans
    useEffect(() => {
        if (!familyId) return
        const ref = collection(db, 'families', familyId, 'weeklyMenus')
        const unsub = onSnapshot(ref, (snap: any) => {
            const planList: WeeklyPlan[] = snap.docs
                .map((d: any) => ({ ...d.data(), id: d.id } as WeeklyPlan))
                .sort((a: WeeklyPlan, b: WeeklyPlan) => {
                    const order: Record<string, number> = { CURRENT: 0, PLANNING: 1, PAST: 2 }
                    const fdayCurrent = getFirstDayOfWeek()
                    const sa = order[getDynamicStatus(a, fdayCurrent)] ?? 3
                    const sb = order[getDynamicStatus(b, fdayCurrent)] ?? 3
                    if (sa !== sb) return sa - sb
                    return b.id.localeCompare(a.id)
                })

            setPlans(planList)

            setSelectedPlanId(prev => {
                if (!prev && planList.length > 0) return planList[0].id
                if (prev && planList.find(p => p.id === prev)) return prev
                return planList.length > 0 ? planList[0].id : null
            })
            setLoading(false)
        })
        return () => unsub()
    }, [familyId])

    // Load recipes for the add-meal modal
    useEffect(() => {
        if (!familyId) return
        const ref = collection(db, 'families', familyId, 'recipes')
        const unsub = onSnapshot(ref, (snap: any) => {
            const list: Recipe[] = snap.docs.map((d: any) => ({ id: d.id, name: d.data().name ?? '(senza nome)' }))
            list.sort((a, b) => a.name.localeCompare(b.name, 'it'))
            setRecipes(list)
        })
        return () => unsub()
    }, [familyId])

    // Always read the *current* plan from the latest plans state (never stale)
    const selectedPlan = plans.find(p => p.id === selectedPlanId) ?? null

    // Compute week date strings using the configured first day of week
    const weekDates: string[] = (() => {
        if (!selectedPlan) return []
        const yw = getYearWeek(selectedPlan)
        if (!yw) {
            // Fallback: extract dates directly from slot keys
            return getAllPlanDates(selectedPlan)
        }
        const computed = getDatesOfWeek(yw.year, yw.week, fday)
        // Validate: check if computed dates have any data in the plan
        const hasData = computed.some(date =>
            (selectedPlan.lunchList?.[date]?.length ?? 0) > 0 ||
            (selectedPlan.dinnerList?.[date]?.length ?? 0) > 0 ||
            (selectedPlan.breakfastList?.[date]?.length ?? 0) > 0 ||
            (selectedPlan.snackList?.[date]?.length ?? 0) > 0 ||
            selectedPlan.lunchSlots?.[date] != null ||
            selectedPlan.dinnerSlots?.[date] != null
        )
        // If computed dates don't match stored keys, use actual stored dates
        if (!hasData) {
            const actual = getAllPlanDates(selectedPlan)
            if (actual.length > 0) return actual
        }
        return computed
    })()

    // Today's date string (local, to match Android LocalDate.now().toString())
    const todayStr = (() => {
        const d = new Date()
        return [
            d.getFullYear(),
            String(d.getMonth() + 1).padStart(2, '0'),
            String(d.getDate()).padStart(2, '0'),
        ].join('-')
    })()

    const exportToShoppingList = async () => {
        if (!selectedPlan || !familyId || !user) return
        setExporting(true)
        try {
            // Collect all unique recipe IDs from the plan
            const allSlots: MealSlot[] = []
            const pushAll = (record: Record<string, MealSlot[]> | undefined) => {
                if (!record) return
                Object.values(record).forEach(list => allSlots.push(...list))
            }
            const pushLegacy = (record: Record<string, MealSlot> | undefined) => {
                if (!record) return
                Object.values(record).forEach(s => { if (s?.recipeId) allSlots.push(s) })
            }

            pushAll(selectedPlan.lunchList)
            pushAll(selectedPlan.dinnerList)
            pushAll(selectedPlan.breakfastList)
            pushAll(selectedPlan.snackList)
            pushLegacy(selectedPlan.lunchSlots)
            pushLegacy(selectedPlan.dinnerSlots)
            pushLegacy(selectedPlan.breakfastSlots)
            pushLegacy(selectedPlan.snackSlots)

            const uniqueSlots = Array.from(
                new Map(allSlots.filter(s => s.recipeId).map(s => [s.recipeId, s])).values()
            )

            let count = 0
            for (const slot of uniqueSlots) {
                // Fetch recipe to get ingredients
                const { getDoc, doc } = await import('firebase/firestore')
                const recipeSnap = await getDoc(doc(db, 'families', familyId, 'recipes', slot.recipeId))
                if (!recipeSnap.exists()) continue
                const recipe: any = recipeSnap.data()

                for (const ing of (recipe.ingredients ?? [])) {
                    await addDoc(collection(db, 'families', familyId, 'shoppingList'), {
                        familyId,
                        name: ing.name,
                        quantity: `${ing.quantity ?? ''} ${ing.unit ?? ''}`.trim(),
                        category: 'Menu Settimanale',
                        checked: false,
                        archived: false,
                        addedBy: user.uid,
                        source: 'FROM_MENU',
                        recipeRef: slot.recipeId,
                        createdAt: Date.now(),
                    })
                    count++
                }
            }
            toast.success(`${count} ingredienti aggiunti alla Lista Spesa!`)
        } catch (e: any) {
            toast.error('Errore esportazione: ' + e.message)
        } finally {
            setExporting(false)
        }
    }

    // Determines whether editing is allowed (only CURRENT and PLANNING)
    const canEdit = selectedPlan
        ? getDynamicStatus(selectedPlan, fday) !== 'PAST'
        : false

    return (
        <AppLayout>
            <div className="page-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: 12 }}>
                <div>
                    <h1 className="page-title">Menu Settimanale</h1>
                    <p className="page-subtitle">Visualizza e pianifica i pasti della settimana</p>
                </div>
                {selectedPlan && (
                    <button className="btn btn-primary" onClick={exportToShoppingList} disabled={exporting}>
                        🛒 {exporting ? 'Esportazione...' : 'Aggiungi menu alla spesa'}
                    </button>
                )}
            </div>

            {loading ? (
                <div style={{ display: 'flex', justifyContent: 'center', padding: '64px 0' }}>
                    <div className="spinner" />
                </div>
            ) : plans.length === 0 ? (
                <div className="empty-state">
                    <div className="empty-icon">📅</div>
                    <h3>Nessun menu pianificato</h3>
                    <p>I menu creati sull&apos;app Android appariranno qui</p>
                </div>
            ) : (
                <>
                    {/* Week selector tabs */}
                    <div style={{ display: 'flex', gap: 8, marginBottom: 24, flexWrap: 'wrap' }}>
                        {plans.map(plan => {
                            const status = getDynamicStatus(plan, fday)
                            const isSelected = selectedPlanId === plan.id
                            return (
                                <button
                                    key={plan.id}
                                    onClick={() => setSelectedPlanId(plan.id)}
                                    className={`chip ${isSelected ? 'chip-primary' : ''}`}
                                    style={{
                                        cursor: 'pointer',
                                        padding: '8px 18px',
                                        fontSize: '0.875rem',
                                        fontWeight: isSelected ? 700 : 400,
                                        border: status === 'CURRENT' && !isSelected ? '2px solid var(--color-primary)' : undefined,
                                    }}
                                >
                                    {status === 'CURRENT' && '📍 '}
                                    {status === 'PLANNING' && '🗓️ '}
                                    {status === 'PAST' && '🕘 '}
                                    {getPlanLabel(plan, fday)}
                                </button>
                            )
                        })}
                    </div>

                    {selectedPlan && (
                        <DayListView
                            plan={selectedPlan}
                            weekDates={weekDates}
                            todayStr={todayStr}
                            familyId={familyId!}
                            canEdit={canEdit}
                            recipes={recipes}
                        />
                    )}
                </>
            )}
        </AppLayout>
    )
}

// ─── DayListView ─────────────────────────────────────────────────────────────

function DayListView({ plan, weekDates, todayStr, familyId, canEdit, recipes }: {
    plan: WeeklyPlan
    weekDates: string[]
    todayStr: string
    familyId: string
    canEdit: boolean
    recipes: Recipe[]
}) {
    // Modal state
    const [modal, setModal] = useState<{
        date: string
        mealType: string
        label: string
    } | null>(null)

    const openModal = (date: string, mealType: string, label: string) => {
        setModal({ date, mealType, label })
    }
    const closeModal = () => setModal(null)

    const handleAddSlot = async (slot: MealSlot) => {
        try {
            const field = mealTypeToListField(modal!.mealType)
            const planRef = doc(db, 'families', familyId, 'weeklyMenus', plan.id)
            const currentList: MealSlot[] = (plan as any)[field]?.[modal!.date] ?? []
            await updateDoc(planRef, {
                [`${field}.${modal!.date}`]: [...currentList, slot],
            })
            toast.success('Aggiunto al menu!')
            closeModal()
        } catch (e: any) {
            toast.error('Errore: ' + e.message)
        }
    }

    const handleRemoveSlot = async (date: string, mealType: string, index: number, slot: MealSlot) => {
        try {
            const field = mealTypeToListField(mealType)
            const planRef = doc(db, 'families', familyId, 'weeklyMenus', plan.id)
            const currentList: MealSlot[] = (plan as any)[field]?.[date] ?? []
            // Filter by index from the newList (not legacy), re-filter legacy separately
            const newList = currentList.filter((_: MealSlot, i: number) => i !== index)
            await updateDoc(planRef, {
                [`${field}.${date}`]: newList,
            })
            toast.success('Rimosso dal menu')
        } catch (e: any) {
            toast.error('Errore: ' + e.message)
        }
    }

    if (weekDates.length === 0) {
        return (
            <div className="empty-state">
                <div className="empty-icon">📅</div>
                <h3>Dati settimana non disponibili</h3>
                <p>ID piano: {plan.id}</p>
            </div>
        )
    }

    return (
        <>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                {weekDates.map(dateStr => {
                    const { day, month, dayOfWeek } = formatDate(dateStr)
                    const isToday = dateStr === todayStr

                    // Enabled flags from the plan (default lunch+dinner if not set)
                    const breakfastEnabled = plan.breakfastEnabled ?? false
                    const snackEnabled = plan.snackEnabled ?? false
                    const lunchEnabled = plan.lunchEnabled ?? true
                    const dinnerEnabled = plan.dinnerEnabled ?? true

                    const breakfastSlots = getMealsFor(plan, 'breakfast', dateStr)
                    const snackSlots = getMealsFor(plan, 'snack', dateStr)
                    const lunchSlots = getMealsFor(plan, 'lunch', dateStr)
                    const dinnerSlots = getMealsFor(plan, 'dinner', dateStr)

                    const hasAnyContent =
                        (breakfastEnabled && breakfastSlots.length > 0) ||
                        (snackEnabled && snackSlots.length > 0) ||
                        (lunchEnabled && lunchSlots.length > 0) ||
                        (dinnerEnabled && dinnerSlots.length > 0)

                    return (
                        <div
                            key={dateStr}
                            style={{
                                background: 'var(--color-surface)',
                                borderRadius: 20,
                                padding: '14px 16px',
                                border: isToday
                                    ? '2px solid var(--color-primary)'
                                    : '2px solid transparent',
                                opacity: hasAnyContent || canEdit ? 1 : 0.55,
                            }}
                        >
                            {/* Day header */}
                            <div style={{
                                fontSize: '0.75rem', fontWeight: 700, letterSpacing: '0.08em',
                                color: isToday ? 'var(--color-primary)' : 'var(--color-on-surface-variant)',
                                marginBottom: 10, textTransform: 'uppercase',
                                display: 'flex', alignItems: 'center', gap: 8
                            }}>
                                {isToday && <span style={{ background: 'var(--color-primary)', color: 'white', borderRadius: 99, padding: '2px 8px', fontSize: '0.7rem' }}>Oggi</span>}
                                {dayOfWeek} {day} {month}
                            </div>

                            {/* Meal rows */}
                            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                                {/* Colazione + Spuntino row */}
                                {(breakfastEnabled || snackEnabled) && (
                                    <div style={{ display: 'flex', gap: 8 }}>
                                        {breakfastEnabled && (
                                            <MealChip
                                                label="☕ Colazione"
                                                mealType="breakfast"
                                                slots={breakfastSlots}
                                                rawList={plan.breakfastList?.[dateStr] ?? []}
                                                familyId={familyId}
                                                canEdit={canEdit}
                                                onAdd={() => openModal(dateStr, 'breakfast', '☕ Colazione')}
                                                onRemove={(i, s) => handleRemoveSlot(dateStr, 'breakfast', i, s)}
                                            />
                                        )}
                                        {snackEnabled && (
                                            <MealChip
                                                label="🍎 Spuntino"
                                                mealType="snack"
                                                slots={snackSlots}
                                                rawList={plan.snackList?.[dateStr] ?? []}
                                                familyId={familyId}
                                                canEdit={canEdit}
                                                onAdd={() => openModal(dateStr, 'snack', '🍎 Spuntino')}
                                                onRemove={(i, s) => handleRemoveSlot(dateStr, 'snack', i, s)}
                                            />
                                        )}
                                    </div>
                                )}

                                {/* Pranzo + Cena row */}
                                {(lunchEnabled || dinnerEnabled) && (
                                    <div style={{ display: 'flex', gap: 8 }}>
                                        {lunchEnabled && (
                                            <MealChip
                                                label="☀️ Pranzo"
                                                mealType="lunch"
                                                slots={lunchSlots}
                                                rawList={plan.lunchList?.[dateStr] ?? []}
                                                familyId={familyId}
                                                canEdit={canEdit}
                                                onAdd={() => openModal(dateStr, 'lunch', '☀️ Pranzo')}
                                                onRemove={(i, s) => handleRemoveSlot(dateStr, 'lunch', i, s)}
                                            />
                                        )}
                                        {dinnerEnabled && (
                                            <MealChip
                                                label="🌙 Cena"
                                                mealType="dinner"
                                                slots={dinnerSlots}
                                                rawList={plan.dinnerList?.[dateStr] ?? []}
                                                familyId={familyId}
                                                canEdit={canEdit}
                                                onAdd={() => openModal(dateStr, 'dinner', '🌙 Cena')}
                                                onRemove={(i, s) => handleRemoveSlot(dateStr, 'dinner', i, s)}
                                            />
                                        )}
                                    </div>
                                )}
                            </div>
                        </div>
                    )
                })}
            </div>

            {/* Add Meal Modal */}
            {modal && (
                <AddMealModal
                    label={modal.label}
                    recipes={recipes}
                    onAdd={handleAddSlot}
                    onClose={closeModal}
                />
            )}
        </>
    )
}

// ─── MealChip ─────────────────────────────────────────────────────────────────

function MealChip({ label, mealType, slots, rawList, familyId, canEdit, onAdd, onRemove }: {
    label: string
    mealType: string
    slots: MealSlot[]
    rawList: MealSlot[]   // the editable list (excluding legacy)
    familyId: string
    canEdit: boolean
    onAdd: () => void
    onRemove: (index: number, slot: MealSlot) => void
}) {
    const hasRecipes = slots.length > 0
    return (
        <div style={{
            flex: 1,
            background: hasRecipes ? 'var(--color-primary-container)' : 'var(--color-surface-variant)',
            borderRadius: 12,
            padding: '10px 12px',
            minHeight: 64,
            display: 'flex',
            flexDirection: 'column',
            gap: 4,
        }}>
            <div style={{
                fontSize: '0.7rem', fontWeight: 700, letterSpacing: '0.05em',
                color: 'var(--color-on-surface-variant)',
                textTransform: 'uppercase', marginBottom: hasRecipes ? 4 : 0,
                display: 'flex', justifyContent: 'space-between', alignItems: 'center',
            }}>
                <span>{label}</span>
                {canEdit && (
                    <button
                        onClick={onAdd}
                        title="Aggiungi pasto"
                        style={{
                            background: 'none',
                            border: 'none',
                            cursor: 'pointer',
                            color: 'var(--color-primary)',
                            fontSize: '1.1rem',
                            lineHeight: 1,
                            padding: '0 2px',
                            borderRadius: 6,
                            display: 'flex',
                            alignItems: 'center',
                        }}
                    >
                        ＋
                    </button>
                )}
            </div>

            {hasRecipes ? (
                slots.map((slot, idx) => {
                    // Only show remove button for items that are in rawList (not legacy)
                    const rawIdx = rawList.findIndex((s, i) =>
                        s.recipeId === slot.recipeId && s.recipeName === slot.recipeName && i === idx - (slots.length - rawList.length)
                    )
                    const isEditable = rawList.some(s => s.recipeId === slot.recipeId && s.recipeName === slot.recipeName)
                    const editableIdx = rawList.findIndex(s => s.recipeId === slot.recipeId && s.recipeName === slot.recipeName)

                    return (
                        <div key={idx} style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                            {slot.recipeId ? (
                                <Link
                                    href={`/recipes/${slot.recipeId}`}
                                    style={{
                                        flex: 1,
                                        fontSize: '0.875rem', fontWeight: 600,
                                        color: 'var(--color-on-primary-container)',
                                        textDecoration: 'none', lineHeight: 1.3,
                                    }}
                                >
                                    {slot.recipeName || '(senza nome)'}
                                    {slot.servings && (
                                        <span style={{ fontWeight: 400, fontSize: '0.75rem', color: 'var(--color-on-surface-variant)', marginLeft: 6 }}>
                                            × {slot.servings}
                                        </span>
                                    )}
                                </Link>
                            ) : (
                                <span style={{ flex: 1, fontSize: '0.875rem', fontWeight: 600, color: 'var(--color-on-primary-container)', lineHeight: 1.3 }}>
                                    {slot.recipeName || '(nota)'}
                                </span>
                            )}
                            {canEdit && isEditable && (
                                <button
                                    onClick={() => onRemove(editableIdx, slot)}
                                    title="Rimuovi"
                                    style={{
                                        background: 'none',
                                        border: 'none',
                                        cursor: 'pointer',
                                        color: 'var(--color-error, #ef4444)',
                                        fontSize: '0.9rem',
                                        lineHeight: 1,
                                        padding: '2px 4px',
                                        borderRadius: 4,
                                        flexShrink: 0,
                                    }}
                                >
                                    ✕
                                </button>
                            )}
                        </div>
                    )
                })
            ) : (
                <span style={{ fontSize: '0.8rem', color: 'var(--color-on-surface-variant)' }}>—</span>
            )}
        </div>
    )
}

// ─── AddMealModal ──────────────────────────────────────────────────────────────

function AddMealModal({ label, recipes, onAdd, onClose }: {
    label: string
    recipes: Recipe[]
    onAdd: (slot: MealSlot) => Promise<void>
    onClose: () => void
}) {
    const [tab, setTab] = useState<'recipe' | 'text'>('recipe')
    const [search, setSearch] = useState('')
    const [freeText, setFreeText] = useState('')
    const [saving, setSaving] = useState(false)
    const inputRef = useRef<HTMLInputElement>(null)

    useEffect(() => {
        setTimeout(() => inputRef.current?.focus(), 100)
    }, [tab])

    const filtered = recipes.filter(r => r.name.toLowerCase().includes(search.toLowerCase()))

    const addRecipe = async (recipe: Recipe) => {
        setSaving(true)
        await onAdd({ recipeId: recipe.id, recipeName: recipe.name })
        setSaving(false)
    }

    const addFreeText = async () => {
        const text = freeText.trim()
        if (!text) return
        setSaving(true)
        await onAdd({ recipeId: '', recipeName: text })
        setSaving(false)
        setFreeText('')
    }

    return (
        <>
            {/* Backdrop */}
            <div
                onClick={onClose}
                style={{
                    position: 'fixed', inset: 0,
                    background: 'rgba(0,0,0,0.55)',
                    backdropFilter: 'blur(4px)',
                    zIndex: 1000,
                }}
            />

            {/* Modal */}
            <div style={{
                position: 'fixed',
                top: '50%', left: '50%',
                transform: 'translate(-50%, -50%)',
                background: 'var(--color-surface)',
                borderRadius: 20,
                padding: '24px',
                width: 'min(480px, 92vw)',
                maxHeight: '80vh',
                display: 'flex',
                flexDirection: 'column',
                gap: 16,
                zIndex: 1001,
                boxShadow: '0 24px 64px rgba(0,0,0,0.4)',
            }}>
                {/* Header */}
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--color-on-surface-variant)', textTransform: 'uppercase', letterSpacing: '0.06em', fontWeight: 700 }}>
                            Aggiungi a
                        </div>
                        <div style={{ fontSize: '1.1rem', fontWeight: 700, color: 'var(--color-on-surface)' }}>
                            {label}
                        </div>
                    </div>
                    <button
                        onClick={onClose}
                        style={{
                            background: 'var(--color-surface-variant)',
                            border: 'none', cursor: 'pointer',
                            borderRadius: 99, width: 32, height: 32,
                            fontSize: '1rem', color: 'var(--color-on-surface-variant)',
                            display: 'flex', alignItems: 'center', justifyContent: 'center',
                        }}
                    >✕</button>
                </div>

                {/* Tabs */}
                <div style={{ display: 'flex', gap: 8, background: 'var(--color-surface-variant)', borderRadius: 12, padding: 4 }}>
                    {(['recipe', 'text'] as const).map(t => (
                        <button
                            key={t}
                            onClick={() => setTab(t)}
                            style={{
                                flex: 1,
                                background: tab === t ? 'var(--color-primary)' : 'transparent',
                                color: tab === t ? 'white' : 'var(--color-on-surface-variant)',
                                border: 'none',
                                borderRadius: 10,
                                padding: '8px 12px',
                                fontWeight: 600,
                                fontSize: '0.85rem',
                                cursor: 'pointer',
                                transition: 'all 0.2s',
                            }}
                        >
                            {t === 'recipe' ? '📖 Ricetta' : '✏️ Testo libero'}
                        </button>
                    ))}
                </div>

                {/* Content */}
                {tab === 'recipe' ? (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 10, overflow: 'hidden' }}>
                        <input
                            ref={inputRef}
                            value={search}
                            onChange={e => setSearch(e.target.value)}
                            placeholder="Cerca ricetta..."
                            style={{
                                background: 'var(--color-surface-variant)',
                                border: '1.5px solid transparent',
                                borderRadius: 10,
                                padding: '10px 14px',
                                fontSize: '0.9rem',
                                color: 'var(--color-on-surface)',
                                outline: 'none',
                            }}
                            onFocus={e => (e.target.style.borderColor = 'var(--color-primary)')}
                            onBlur={e => (e.target.style.borderColor = 'transparent')}
                        />
                        <div style={{ overflowY: 'auto', maxHeight: '40vh', display: 'flex', flexDirection: 'column', gap: 4 }}>
                            {filtered.length === 0 ? (
                                <div style={{ textAlign: 'center', color: 'var(--color-on-surface-variant)', padding: 24, fontSize: '0.9rem' }}>
                                    Nessuna ricetta trovata
                                </div>
                            ) : filtered.map(recipe => (
                                <button
                                    key={recipe.id}
                                    onClick={() => addRecipe(recipe)}
                                    disabled={saving}
                                    style={{
                                        background: 'var(--color-surface-variant)',
                                        border: 'none',
                                        borderRadius: 10,
                                        padding: '12px 14px',
                                        textAlign: 'left',
                                        cursor: 'pointer',
                                        fontSize: '0.9rem',
                                        fontWeight: 500,
                                        color: 'var(--color-on-surface)',
                                        transition: 'background 0.15s',
                                    }}
                                    onMouseOver={e => ((e.target as HTMLElement).style.background = 'var(--color-primary-container)')}
                                    onMouseOut={e => ((e.target as HTMLElement).style.background = 'var(--color-surface-variant)')}
                                >
                                    📖 {recipe.name}
                                </button>
                            ))}
                        </div>
                    </div>
                ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                        <input
                            ref={inputRef}
                            value={freeText}
                            onChange={e => setFreeText(e.target.value)}
                            onKeyDown={e => { if (e.key === 'Enter') addFreeText() }}
                            placeholder="Es: Pasta al pomodoro, Insalata mista..."
                            style={{
                                background: 'var(--color-surface-variant)',
                                border: '1.5px solid transparent',
                                borderRadius: 10,
                                padding: '10px 14px',
                                fontSize: '0.9rem',
                                color: 'var(--color-on-surface)',
                                outline: 'none',
                            }}
                            onFocus={e => (e.target.style.borderColor = 'var(--color-primary)')}
                            onBlur={e => (e.target.style.borderColor = 'transparent')}
                        />
                        <button
                            onClick={addFreeText}
                            disabled={saving || !freeText.trim()}
                            className="btn btn-primary"
                            style={{ width: '100%' }}
                        >
                            {saving ? 'Salvataggio...' : 'Aggiungi'}
                        </button>
                    </div>
                )}
            </div>
        </>
    )
}
