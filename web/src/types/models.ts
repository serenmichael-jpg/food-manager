// Mirrors the Android data models exactly

export interface Recipe {
    id: string
    familyId: string
    name: string
    category: string
    servings: number
    prepTimeMinutes: number
    imageUrl: string
    ingredients: RecipeIngredient[]
    instructions: string
    tags: string[]
    createdBy: string
    authorName: string
    authorNickname: string
    createdAt: number
    rating: number
    usageCount: number
    calories: number
    carbohydrates: number
    fats: number
    proteins: number
    nutritionalIndex: number
}

export interface RecipeIngredient {
    name: string
    quantity: string
    unit: string
}

export interface ShoppingItem {
    id: string
    familyId: string
    name: string
    quantity: string
    category: string
    checked: boolean
    archived: boolean
    addedBy: string
    source: 'MANUAL' | 'FROM_RECIPE' | 'FROM_MENU'
    recipeRef: string
    createdAt: number
}

export interface FamilyUser {
    id: string
    uid: string
    displayName: string
    nickname: string
    email: string
    photoUrl: string
    familyId: string
    role: string
}

export interface Family {
    id: string
    name: string
    inviteCode: string
    createdBy: string
    createdAt: number
    members: string[]
}
