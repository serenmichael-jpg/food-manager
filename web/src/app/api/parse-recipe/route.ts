import { NextRequest, NextResponse } from 'next/server'
import { GoogleGenerativeAI } from '@google/generative-ai'
import * as cheerio from 'cheerio'

const genAI = new GoogleGenerativeAI(process.env.GEMINI_API_KEY || '')
const model = genAI.getGenerativeModel({
    model: 'gemini-2.5-flash',
    generationConfig: {
        temperature: 0.1,
        responseMimeType: 'application/json'
    }
})

function buildPrompt(text: string, existingIngredients: string[], isImage = false) {
    const ingredientsPromptContext = existingIngredients.length > 0
        ? `Se un ingrediente nella ricetta è uguale o molto simile a uno di questa lista (es. per numero singolare/plurale o sinonimi facili) DEVI usare ESATTAMENTE il nome che trovi qui in questa lista. \nLista ingredienti noti: ${existingIngredients.join(', ')}`
        : ''

    const sourceInstruction = isImage
        ? `IMMAGINE FORNITA:\nAnalizza visivamente l'immagine fornita (estrai tutto il testo presente).\n${text}`
        : `TESTO DA ANALIZZARE:\n${text}`

    return `Analizza i dati seguenti e estrai la ricetta. 
Regole di formattazione OBBLIGATORIE sulle stringhe estratte:
1. Correggi l'uso eccessivo o non necessario delle lettere maiuscole (es. usa il minuscolo per gli ingredienti tranne l'iniziale se serve, rendi il testo leggibile).
2. Per il campo "instructions" (Procedimento), restituisci i passaggi strutturati in punti dell'elenco separati da ritorni a capo (es. "1. Primo passo\\n2. Secondo passo\\n..."). UN TESTO UNICO SENZA SEPARAZIONI NON È ACCETTATO.
3. ${ingredientsPromptContext}
4. Calcola i valori nutrizionali per UNA SINGOLA PORZIONE (1 serving) basandoti sugli ingredienti e le quantità indicate. Se mancano pesi precisi, fai una stima realista (es. 1 cucchiaio d'olio = 90kcal).
5. Calcola un indice nutrizionale da 1 a 10 (1=poco salutare/molto grasso/zuccherino, 10=molto bilanciato/salutare, basato sul bilanciamento dei macronutrienti).

Rispondi SOLO con un JSON valido con questa struttura esatta, senza testo aggiuntivo:
{
  "name": "Nome della ricetta in italiano",
  "category": "Categoria (scegli tra: Antipasti, Primi, Secondi, Contorni, Dolci, Pizze, Zuppe, Altro)",
  "servings": 4,
  "prepTimeMinutes": 30,
  "ingredients": [
    {"name": "ingrediente", "quantity": "320", "unit": "g"}
  ],
  "instructions": "Istruzioni complete passo per passo, in italiano, separate da ritorni a capo (es. 1. ...\\n\\n2. ...)",
  "calories": 450,
  "carbohydrates": 45.5,
  "fats": 15.2,
  "proteins": 25.0,
  "nutritionalIndex": 7
}

Se l'input non contiene una ricetta, restituisci: {"error": "Nessuna ricetta trovata"}

${sourceInstruction}`
}

function extractJson(text: string) {
    const match = text.match(/\{[\s\S]*\}/)
    return match ? match[0] : text.trim()
}

export async function POST(req: NextRequest) {
    try {
        if (!process.env.GEMINI_API_KEY) {
            throw new Error('GEMINI_API_KEY non configurata sul server')
        }

        const body = await req.json()
        const { type, content, existingIngredients = [] } = body
        // type: "url" | "text" | "image"
        // content: url string | text string | base64 image string ("data:image/jpeg;base64,...")

        let textToParse = ''
        let isImage = false
        let imagePart: any = null

        if (type === 'url') {
            let sanitizedUrl = content.trim()
            if (!sanitizedUrl.startsWith('http://') && !sanitizedUrl.startsWith('https://')) {
                sanitizedUrl = 'https://' + sanitizedUrl
            }
            try {
                const res = await fetch(sanitizedUrl, {
                    headers: {
                        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36'
                    }
                })
                if (!res.ok) throw new Error(`HTTP Error ${res.status}`)
                const html = await res.text()
                const $ = cheerio.load(html)
                $('script, style, nav, footer, header, aside, .ad, .ads, .sidebar, .comments').remove()
                const text = $('article, main, .recipe-content, .entry-content, #recipe-container').first().text() || $('body').text()
                textToParse = text.replace(/\s+/g, ' ').trim()
                if (textToParse.length < 50) throw new Error('Testo estratto insufficiente')
            } catch (e: any) {
                return NextResponse.json({ error: 'Impossibile estrarre dati dal sito: ' + e.message }, { status: 400 })
            }
        } else if (type === 'text') {
            textToParse = content.substring(0, 12000)
        } else if (type === 'image') {
            isImage = true
            textToParse = "Trascrivi fedelmente la ricetta estraendola da questa immagine. Correggi gli eventuali errori di battitura o di ritaglio della foto."

            // Format for Gemini:
            const commaIndex = content.indexOf(',')
            const base64Str = commaIndex !== -1 ? content.substring(commaIndex + 1) : content
            const mimeMatch = content.match(/data:([^;]+);/)
            const mimeType = mimeMatch ? mimeMatch[1] : 'image/jpeg'

            imagePart = {
                inlineData: {
                    data: base64Str,
                    mimeType
                }
            }
        } else {
            return NextResponse.json({ error: 'Tipo di importazione non valido' }, { status: 400 })
        }

        const prompt = buildPrompt(textToParse, existingIngredients, isImage)

        let result
        if (isImage && imagePart) {
            result = await model.generateContent([prompt, imagePart])
        } else {
            result = await model.generateContent(prompt)
        }

        const responseText = result.response.text()
        if (!responseText) {
            throw new Error("L'AI non ha restituito alcun contenuto")
        }

        const cleanJson = extractJson(responseText)
        const parsed = JSON.parse(cleanJson)

        if (parsed.error && parsed.error.trim() !== '') {
            return NextResponse.json({ error: `AI Error: ${parsed.error}` }, { status: 400 })
        }

        return NextResponse.json({ recipe: parsed })

    } catch (e: any) {
        console.error('Gemini API Error:', e)
        let msg = e.message || 'Errore sconosciuto'
        if (msg.includes('429') || msg.includes('quota') || msg.includes('limit')) {
            msg = "Sono esauriti i token dell'amministratore dell'app. Riprova più tardi."
        }
        return NextResponse.json({ error: msg }, { status: 500 })
    }
}
