package com.homecore.taskcart.assist

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

enum class AssistIntent(val wireValue: String) {
    @SerialName("tarefa")
    TAREFA("tarefa"),

    @SerialName("compra")
    COMPRA("compra"),

    @SerialName("reembolso")
    REEMBOLSO("reembolso"),

    @SerialName("concluir")
    CONCLUIR("concluir"),

    @SerialName("indefinido")
    INDEFINIDO("indefinido");

    companion object {
        fun fromWire(raw: String?): AssistIntent = when (raw?.trim()?.lowercase()) {
            "tarefa", "task" -> TAREFA
            "compra", "shopping" -> COMPRA
            "reembolso", "reimbursement" -> REEMBOLSO
            "concluir", "complete", "done", "resolver" -> CONCLUIR
            else -> INDEFINIDO
        }
    }
}

data class LocalIntentResult(
    val intent: AssistIntent,
    val evidencia: String,
    val camposFaltantes: List<String>,
    val usedLocalLlm: Boolean,
    val isReceiptDocument: Boolean = false,
    val rawCleanText: String = ""
)

@Serializable
private data class LlmIntentJson(
    val intent: String = "indefinido",
    val evidencia: String = "",
    @SerialName("campos_faltantes")
    val camposFaltantes: List<String> = emptyList()
)

object LocalIntentClassifier {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val shoppingKeywords = listOf(
        "comprar", "compra", "mercado", "supermercado", "hortifruti", "padaria",
        "farmácia", "farmacia", "açougue", "acougue", "lidl", "aldi", "tesco",
        "dunnes", "carrefour", "batata", "leite", "pão", "pao", "arroz", "feijão",
        "feijao", "ovos", "ovo", "café", "cafe", "manteiga", "queijo", "fruta",
        "verdura", "sabão", "sabao", "detergente", "papel higiênico", "shampoo", "atum"
    )

    private val reimbursementKeywords = listOf(
        "reembolso", "reembolsar", "comprovante", "recibo", "nota fiscal",
        "nf-e", "consulta médica", "consulta medica", "despesa", "receipt",
        "invoice", "reimbursement"
    )

    private val strongReceiptDocumentKeywords = listOf(
        "recibo", "comprovante", "nota fiscal", "nf-e", "nfe", "nfce", "cupom fiscal",
        "receipt", "invoice", "tax invoice", "payment receipt", "official receipt",
        "medical receipt", "proof of payment", "recebemos de", "received from",
        "amount paid", "valor pago", "date of treatment", "statement of account"
    )

    private val monetaryAmountRegex = Regex(
        """(€|r\$|£|\$|eur|brl)\s*\d+([.,]\d{1,2})?|\d+[.,]\d{2}\s*(€|eur|brl)|\b(total|subtotal|fee|pago|paid|valor|amount)\b[:\s€$£r]*\d+([.,]\d{1,2})?"""
    )

    private val receiptBillingSignals = listOf(
        "total", "subtotal", "vat", "iva", "tax", "paid", "pago", "payment", "pagamento",
        "patient", "paciente", "client", "cliente", "clinic", "clinica",
        "pharmacy", "farmacia", "hospital", "dental", "dentist", "dentista",
        "doctor", "dr.", "practitioner", "psychotherapy", "counselling",
        "consultation", "consulta", "fee", "visa", "mastercard", "debit", "credit",
        "cnpj", "cpf", "troco", "change", "treatment", "tratamento", "fatura",
        "pix", "beneficiary", "beneficiario"
    )

    private val paidConfirmationSignals = listOf(
        "paid", "pago", "total", "subtotal", "vat", "iva", "patient", "paciente",
        "cnpj", "cpf", "received from", "recebemos de", "amount paid", "valor pago", "fee"
    )

    private val futureBillIntentSignals = listOf(
        "pagar ", "preciso ", "tenho que", "lembrar ", "amanha", "vence "
    )

    private val taskKeywords = listOf(
        "lembrar", "tarefa", "pagar", "agendar", "marcar", "ligar", "enviar",
        "fazer", "resolver", "buscar", "levar", "reunião", "reuniao", "dentista",
        "médico", "medico", "conta", "boleto", "amanhã", "amanha", "hoje",
        "preciso", "tenho que", "não esquecer", "nao esquecer", "limpar",
        "arrumar", "consertar", "revisar", "entregar", "devolver", "confirmar",
        "cancelar", "renovar", "estudar", "consulta", "urgente", "depois de amanhã",
        "atualizar", "alterar", "contratar", "verificar", "checar", "trocar", "mudar"
    )

    private val uiNoiseExactLines = setOf(
        "voice message", "mensagem de voz", "audio message", "áudio", "audio",
        "foto", "photo", "imagem", "image", "vídeo", "video", "sticker",
        "figurinha", "gif", "documento", "document", "arquivo", "file",
        "encaminhada", "forwarded", "mensagem encaminhada", "online",
        "digitando", "digitando...", "typing", "typing...", "gravando áudio",
        "gravando audio", "play", "pause", "reproduzir", "pausar",
        "lida", "entregue", "visto", "hoje", "ontem"
    )

    fun buildPrompt(capturedText: String, isQwen3: Boolean = true): String {
        val clipped = capturedText.trim().take(2400)
        val noThinkSuffix = if (isQwen3) "\n/no_think" else ""
        val assistantPrefill = if (isQwen3) "<think>\n\n</think>\n" else ""
        return """
            <|im_start|>system
            Classificador offline. Responda APENAS JSON válido:
            {"intent":"tarefa|compra|reembolso|concluir|indefinido","evidencia":"trecho exato sem ruído","campos_faltantes":[]}
            Regras:
            1. Passado/estado pronto indicando ação já feita/comprada/paga/limpa/regada ("já comprei leite", "reguei as plantas", "caixa de areia limpa") -> "concluir" (NUNCA para infinitivo/imperativo/futuro como "Limpar caixa de areia", "Comprar leite", "?" ou "não"/"ainda não").
            2. Compra futura/produto/mercado/farmácia -> "compra" (nunca "tarefa").
            3. Recibo/invoice/nota fiscal/comprovante/reembolso -> "reembolso", faltantes entre ["valor","data","comprovante"].
            4. Ação/compromisso futuro sem compra/reembolso -> "tarefa".
            5. Conversa casual, saudação ou rótulo de UI/mídia -> "indefinido".
            6. Em "evidencia", copie todas as linhas/itens originais sem resumir, sem remover itens e sem reescrever verbos nem remover nomes.
            <|im_end|>
            <|im_start|>user
            $clipped$noThinkSuffix
            <|im_end|>
            <|im_start|>assistant
            $assistantPrefill
        """.trimIndent()
    }

    suspend fun classify(
        context: Context,
        capturedText: String,
        fromOcr: Boolean = false
    ): LocalIntentResult = withContext(Dispatchers.Default) {
        val cleanText = capturedText.trim()
        if (cleanText.isBlank()) {
            return@withContext LocalIntentResult(
                intent = AssistIntent.INDEFINIDO,
                evidencia = "",
                camposFaltantes = emptyList(),
                usedLocalLlm = false,
                isReceiptDocument = false
            )
        }

        val modelFile = LocalModelManager.getInstalledModelFile(context)
        if (modelFile != null) {
            val llmResult = runOnDemandMediaPipe(context, modelFile, cleanText)
            if (llmResult != null) {
                return@withContext enforceSemanticRules(
                    result = llmResult,
                    rawCapturedText = cleanText,
                    fromOcr = fromOcr
                )
            }
        }

        classifyHeuristically(cleanText, fromOcr = fromOcr)
    }

    private fun runOnDemandMediaPipe(
        context: Context,
        modelFile: File,
        capturedText: String
    ): LocalIntentResult? {
        var llm: LlmInference? = null
        return try {
            val isQwen3 = modelFile.name.contains("qwen3", ignoreCase = true)
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(1024)
                .build()
            llm = LlmInference.createFromOptions(context, options)
            val rawResponse = llm.generateResponse(buildPrompt(capturedText, isQwen3 = isQwen3))
            parseModelJsonResponse(rawResponse, capturedText, usedLocalLlm = true)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { llm?.close() }
        }
    }

    internal fun parseModelJsonResponse(
        rawOutput: String,
        fallbackRawText: String,
        usedLocalLlm: Boolean
    ): LocalIntentResult? {
        val withoutThink = rawOutput
            .replace(Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<think>[\s\S]*$""", RegexOption.IGNORE_CASE), "")
        val stripped = withoutThink
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val startIdx = stripped.indexOf('{')
        val endIdx = stripped.lastIndexOf('}')
        if (startIdx == -1 || endIdx <= startIdx) return null

        val jsonSlice = stripped.substring(startIdx, endIdx + 1)
        val parsed = runCatching { json.decodeFromString<LlmIntentJson>(jsonSlice) }.getOrNull()
            ?: return null

        val intent = AssistIntent.fromWire(parsed.intent)
        val evidence = parsed.evidencia.trim().ifBlank { extractCleanEvidence(fallbackRawText) }
        val missing = parsed.camposFaltantes
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()

        return LocalIntentResult(
            intent = intent,
            evidencia = evidence,
            camposFaltantes = missing,
            usedLocalLlm = usedLocalLlm
        )
    }

    internal fun enforceSemanticRules(
        result: LocalIntentResult,
        rawCapturedText: String = result.evidencia,
        fromOcr: Boolean = false
    ): LocalIntentResult {
        val receiptDoc = hasReceiptDocumentEvidence(rawCapturedText, fromOcr) ||
            hasReceiptDocumentEvidence(result.evidencia, fromOcr)

        val rawClean = extractCleanEvidence(rawCapturedText, isReceipt = receiptDoc)
        val llmClean = extractCleanEvidence(result.evidencia, isReceipt = receiptDoc)

        if (receiptDoc) {
            val preferredReceipt = if (rawClean.length >= llmClean.length) rawClean else llmClean
            if (preferredReceipt.isBlank()) {
                return result.copy(
                    intent = AssistIntent.INDEFINIDO,
                    evidencia = "",
                    camposFaltantes = emptyList(),
                    isReceiptDocument = false,
                    rawCleanText = rawClean
                )
            }
            return result.copy(
                intent = AssistIntent.REEMBOLSO,
                evidencia = preferredReceipt,
                camposFaltantes = detectMissingReimbursementFields(preferredReceipt),
                isReceiptDocument = true,
                rawCleanText = rawClean
            )
        }

        if (rawClean.isBlank() && llmClean.isBlank()) {
            return result.copy(
                intent = AssistIntent.INDEFINIDO,
                evidencia = "",
                camposFaltantes = emptyList(),
                isReceiptDocument = false,
                rawCleanText = ""
            )
        }

        val rawHasCompletion = rawClean.isNotBlank() && hasCompletionEvidence(rawClean)
        val llmHasCompletion = llmClean.isNotBlank() && hasCompletionEvidence(llmClean)
        val isCompletion = result.intent != AssistIntent.REEMBOLSO && (rawHasCompletion || llmHasCompletion)

        val finalEvidence = when {
            isCompletion -> if (rawHasCompletion) rawClean else llmClean
            rawClean.isNotBlank() && (
                llmClean.isBlank() ||
                    rawClean.lines().size > llmClean.lines().size ||
                    !rawClean.contains(llmClean, ignoreCase = true)
                ) -> rawClean
            llmClean.isNotBlank() -> llmClean
            else -> rawClean
        }

        val lower = finalEvidence.lowercase()
        val correctedIntent = when {
            isCompletion -> AssistIntent.CONCLUIR
            result.intent == AssistIntent.CONCLUIR -> {
                when {
                    hasShoppingSignal(lower) -> AssistIntent.COMPRA
                    taskKeywords.any { lower.contains(it) } || startsWithInfinitiveActionVerb(lower) -> AssistIntent.TAREFA
                    else -> AssistIntent.INDEFINIDO
                }
            }
            result.intent == AssistIntent.TAREFA && hasShoppingSignal(lower) -> AssistIntent.COMPRA
            else -> result.intent
        }
        val correctedMissing = if (correctedIntent == AssistIntent.REEMBOLSO) {
            (result.camposFaltantes + detectMissingReimbursementFields(finalEvidence)).distinct()
        } else {
            result.camposFaltantes
        }
        return result.copy(
            intent = correctedIntent,
            evidencia = finalEvidence,
            camposFaltantes = correctedMissing,
            isReceiptDocument = false,
            rawCleanText = rawClean.ifBlank { finalEvidence }
        )
    }

    fun classifyHeuristically(rawText: String, fromOcr: Boolean = false): LocalIntentResult {
        val receiptDoc = hasReceiptDocumentEvidence(rawText, fromOcr)
        val evidence = extractCleanEvidence(rawText, isReceipt = receiptDoc)
        if (evidence.isBlank()) {
            return LocalIntentResult(AssistIntent.INDEFINIDO, "", emptyList(), usedLocalLlm = false, rawCleanText = "")
        }
        val lower = evidence.lowercase()

        if (receiptDoc || reimbursementKeywords.any { lower.contains(it) }) {
            return LocalIntentResult(
                intent = AssistIntent.REEMBOLSO,
                evidencia = evidence,
                camposFaltantes = detectMissingReimbursementFields(evidence),
                usedLocalLlm = false,
                isReceiptDocument = receiptDoc,
                rawCleanText = evidence
            )
        }

        if (isCompletionStatement(lower)) {
            return LocalIntentResult(
                intent = AssistIntent.CONCLUIR,
                evidencia = evidence,
                camposFaltantes = emptyList(),
                usedLocalLlm = false,
                rawCleanText = evidence
            )
        }

        if (hasShoppingSignal(lower)) {
            return LocalIntentResult(
                intent = AssistIntent.COMPRA,
                evidencia = evidence,
                camposFaltantes = emptyList(),
                usedLocalLlm = false,
                rawCleanText = evidence
            )
        }

        if (taskKeywords.any { lower.contains(it) } || startsWithInfinitiveActionVerb(lower)) {
            return LocalIntentResult(
                intent = AssistIntent.TAREFA,
                evidencia = evidence,
                camposFaltantes = emptyList(),
                usedLocalLlm = false,
                rawCleanText = evidence
            )
        }

        return LocalIntentResult(
            intent = AssistIntent.INDEFINIDO,
            evidencia = evidence,
            camposFaltantes = emptyList(),
            usedLocalLlm = false,
            rawCleanText = evidence
        )
    }

    private fun stripDiacritics(input: String): String =
        input
            .replace("á", "a").replace("à", "a").replace("â", "a").replace("ã", "a").replace("ä", "a")
            .replace("Á", "A").replace("À", "A").replace("Â", "A").replace("Ã", "A").replace("Ä", "A")
            .replace("é", "e").replace("è", "e").replace("ê", "e").replace("ë", "e")
            .replace("É", "E").replace("È", "E").replace("Ê", "E").replace("Ë", "E")
            .replace("í", "i").replace("ì", "i").replace("î", "i").replace("ï", "i")
            .replace("Í", "I").replace("Ì", "I").replace("Î", "I").replace("Ï", "I")
            .replace("ó", "o").replace("ò", "o").replace("ô", "o").replace("õ", "o").replace("ö", "o")
            .replace("Ó", "O").replace("Ò", "O").replace("Ô", "O").replace("Õ", "O").replace("Ö", "O")
            .replace("ú", "u").replace("ù", "u").replace("û", "u").replace("ü", "u")
            .replace("Ú", "U").replace("Ù", "U").replace("Û", "U").replace("Ü", "U")
            .replace("ç", "c").replace("Ç", "C")

    fun looksLikeReceipt(rawText: String): Boolean {
        val norm = stripDiacritics(rawText)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm.isBlank()) return false

        val hasStrongKeyword = strongReceiptDocumentKeywords.any { norm.contains(it) }
        val hasMonetaryAmount = monetaryAmountRegex.containsMatchIn(norm)
        val billingSignalCount = receiptBillingSignals.count { norm.contains(it) }
        val hasFutureBillIntent = futureBillIntentSignals.any { norm.contains(it) }
        val paidSignalCount = paidConfirmationSignals.count { norm.contains(it) }

        if (!hasStrongKeyword && hasFutureBillIntent && paidSignalCount < 2) {
            return false
        }
        return hasStrongKeyword || (hasMonetaryAmount && billingSignalCount >= 2)
    }

    fun hasReceiptDocumentEvidence(rawText: String, fromOcr: Boolean = false): Boolean {
        if (looksLikeReceipt(rawText)) return true
        if (!fromOcr) return false
        val norm = stripDiacritics(rawText).lowercase()
        return reimbursementKeywords.any { norm.contains(stripDiacritics(it)) }
    }

    private val completionNegationsOrFuture = listOf(
        "nao ", "ainda nao", "preciso ", "tenho que", "tenho de", "vou ", "vamos ",
        "quero ", "queria ", "lembrar de", "esqueci", "falta ", "faltou ", "devo ",
        "tem que", "amanha", "depois de amanha", "precisava ", "era pra", "era para"
    )

    private val exactCompletionConfirmations = setOf(
        "feito", "concluido", "resolvido", "pronto", "ta feito", "ja fiz", "ja foi"
    )

    private val completionPhrases = listOf(
        "acabei de ", "conclui ", "finalizei ", "terminei ", "ta feito", "tudo feito",
        "esta feito", "foi feito", "ja foi ", "ja esta ", "ja ta ", "ja deu",
        "already bought", "already did", "already done"
    )

    private val rarPreteriteEiVerbs = setOf(
        "preparei", "separei", "reparei", "parei", "declarei", "liberei", "alterei",
        "esperei", "operei", "tirei", "retirei", "aspirei", "virei", "admirei",
        "respirei", "estirei", "girei", "encerei", "encerrei", "forrei"
    )

    private val syntheticFutureExceptions = setOf(
        "farei", "irei", "serei", "terei", "verei", "direi", "darei",
        "trarei", "porei", "saberei", "poderei", "quererei"
    )

    private val casualNonCompletionVerbs = setOf(
        "sei", "soube", "achei", "achou", "gostei", "gostou", "amei", "amou",
        "adorei", "adorou", "odiei", "odiou", "detestei", "detestou", "pensei", "pensou",
        "sonhei", "sonhou", "cheguei", "chegou", "acordei", "acordou", "voltei", "voltou",
        "entrei", "entrou", "fiquei", "ficou", "chorei", "chorou", "gritei", "gritou",
        "cantei", "cantou", "dancei", "dancou", "andei", "andou", "esqueci", "esqueceu",
        "lembrei", "lembrou", "precisei", "precisou", "tentei", "tentou",
        "comecei", "comecou", "errei", "errou", "ganhei", "ganhou", "perdi", "perdeu",
        "viajei", "viajou", "morei", "morou", "trabalhei", "trabalhou",
        "almocei", "almocou", "jantei", "jantou", "dormi", "dormiu",
        "sai", "saiu", "estive", "esteve", "tive", "teve", "vi", "viu",
        "ouvi", "ouviu", "senti", "sentiu", "volei", "hoquei", "joquei",
        "esperei", "esperou", "falei", "falou"
    )

    private val explicitPastActionVerbs = setOf(
        "fiz", "fizemos", "dei", "demos", "pus", "trouxe", "trouxemos",
        "fui", "fomos", "resolvi", "devolvi", "recolhi", "abri", "varri",
        "estendi", "preenchi", "imprimi", "pedi", "respondi", "conferi",
        "corrigi", "transferi", "emiti", "conclui", "removi", "enchi",
        "recebi", "subi", "desci", "assisti", "li"
    )

    private val explicitThirdPersonPastVerbs = setOf(
        "fez", "deu", "pos", "foi", "abriu", "pediu", "resolveu", "devolveu",
        "recolheu", "varreu", "estendeu", "preencheu", "imprimiu", "respondeu",
        "conferiu", "corrigiu", "transferiu", "emitiu", "concluiu", "removeu",
        "encheu", "recebeu", "subiu", "desceu", "assistiu", "leu"
    )

    private val nonPastAfterJaWords = setOf(
        "que", "ja", "era", "sei", "estou", "vou", "vamos", "pode", "tem", "faz", "nao"
    )

    private val completionLeadingPrefixes = setOf(
        "eu", "nos", "hoje", "ontem", "agora", "aqui", "pronto", "ok",
        "beleza", "blz", "oi", "ola", "amor", "vida", "bem", "ai",
        "entao", "alias", "ah", "ops"
    )

    private val completionTokenRegex = Regex("[a-z0-9]+")

    private fun isSyntheticFutureEi(tok: String): Boolean {
        if (tok in syntheticFutureExceptions) return true
        return tok.length >= 6 &&
            (tok.endsWith("arei") || tok.endsWith("erei") || tok.endsWith("irei")) &&
            tok !in rarPreteriteEiVerbs
    }

    private fun isPastFirstPersonActionVerb(tok: String): Boolean {
        if (tok in casualNonCompletionVerbs || isSyntheticFutureEi(tok)) return false
        return tok in explicitPastActionVerbs || (tok.length >= 5 && tok.endsWith("ei"))
    }

    private fun isPastVerbAfterJa(tok: String): Boolean {
        if (tok in casualNonCompletionVerbs || isSyntheticFutureEi(tok) || tok in nonPastAfterJaWords) {
            return false
        }
        return isPastFirstPersonActionVerb(tok) ||
            tok in explicitThirdPersonPastVerbs ||
            (tok.length >= 5 && (tok.endsWith("ou") || tok.endsWith("eu") || tok.endsWith("iu"))) ||
            (tok.length >= 6 && (tok.endsWith("amos") || tok.endsWith("emos") || tok.endsWith("imos")))
    }

    internal fun isCompletionStatement(lower: String): Boolean {
        var previousLineWasNegation = false
        for (rawLine in lower.lines()) {
            val clean = stripDiacritics(rawLine)
                .lowercase()
                .replace(Regex("\\s+"), " ")
                .trim()
            if (clean.isBlank()) continue

            if (clean == "nao" || clean == "ainda nao") {
                previousLineWasNegation = true
                continue
            }
            if (previousLineWasNegation) {
                previousLineWasNegation = false
                continue
            }

            if (clean.contains("?") || completionNegationsOrFuture.any { clean.contains(it) }) {
                continue
            }

            if (clean in exactCompletionConfirmations || completionPhrases.any { clean.contains(it) }) {
                return true
            }

            val tokens = completionTokenRegex.findAll(clean).map { it.value }.toList()
            if (tokens.isEmpty()) continue

            val hasJaPastVerb = (0 until tokens.size - 1).any { i ->
                tokens[i] == "ja" && isPastVerbAfterJa(tokens[i + 1])
            }
            if (hasJaPastVerb) return true

            if (tokens.size >= 2 && isPastFirstPersonActionVerb(tokens[0])) {
                return true
            }

            if (tokens.size >= 3 && tokens[0] in completionLeadingPrefixes && isPastFirstPersonActionVerb(tokens[1])) {
                return true
            }

            val hasCompoundPastVerb = (1 until tokens.size - 1).any { i ->
                tokens[i] == "e" && isPastFirstPersonActionVerb(tokens[i + 1])
            }
            if (hasCompoundPastVerb) return true
        }
        return false
    }

    private val completedStateWords = setOf(
        "limpo", "limpa", "limpos", "limpas", "limpinho", "limpinha", "limpinhos", "limpinhas",
        "molhado", "molhada", "molhados", "molhadas", "regado", "regada", "regados", "regadas",
        "pago", "paga", "pagos", "pagas", "comprado", "comprada", "comprados", "compradas",
        "feito", "feita", "feitos", "feitas", "pronto", "pronta", "prontos", "prontas",
        "resolvido", "resolvida", "resolvidos", "resolvidas", "lavado", "lavada", "lavados", "lavadas",
        "arrumado", "arrumada", "arrumados", "arrumadas", "trocado", "trocada", "trocados", "trocadas",
        "tirado", "tirada", "tirados", "tiradas", "enviado", "enviada", "enviados", "enviadas",
        "entregue", "entregues", "concluido", "concluida", "concluidos", "concluidas",
        "finalizado", "finalizada", "finalizados", "finalizadas", "marcado", "marcada", "marcados", "marcadas",
        "agendado", "agendada", "agendados", "agendadas", "devolvido", "devolvida", "devolvidos", "devolvidas",
        "podado", "podada", "podados", "podadas", "guardado", "guardada", "guardados", "guardadas",
        "consertado", "consertada", "consertados", "consertadas", "abastecido", "abastecida", "abastecidos", "abastecidas",
        "ok", "done", "paid", "clean", "bought"
    )

    private val nonVerbArErIrNouns = setOf(
        "celular", "acucar", "colher", "talher", "mulher", "motor", "setor", "calor", "valor",
        "lugar", "andar", "jantar", "lazer", "prazer", "poder", "halter", "mar", "par",
        "lar", "bar", "cor", "dor", "flor"
    )

    private val copulaWords = setOf(
        "ta", "tao", "esta", "estao", "ficou", "ficaram", "foi", "foram"
    )

    private val jaFollowerWords = setOf("tem", "deu", "chegou", "veio", "aqui")

    private val completionAdverbWords = setOf("bem", "muito", "super", "tudo", "todo", "toda", "ja")

    private val determinerWords = setOf(
        "a", "o", "as", "os", "um", "uma", "esse", "essa", "este", "esta", "meu", "minha", "seu", "sua"
    )

    private fun isActionInfinitiveVerb(tok: String): Boolean {
        if (tok in nonVerbArErIrNouns) return false
        return tok in setOf("por", "ler", "dar", "ver") ||
            (tok.length >= 4 && (tok.endsWith("ar") || tok.endsWith("er") || tok.endsWith("ir")))
    }

    private fun startsWithInfinitiveActionVerb(lower: String): Boolean {
        val clean = stripDiacritics(lower).lowercase().trim()
        val firstTok = completionTokenRegex.find(clean)?.value ?: return false
        return isActionInfinitiveVerb(firstTok)
    }

    internal fun hasCompletionEvidence(text: String): Boolean {
        if (isCompletionStatement(text.lowercase())) return true

        var previousLineWasNegation = false
        for (rawLine in text.lines()) {
            val clean = stripDiacritics(rawLine)
                .lowercase()
                .replace(Regex("\\s+"), " ")
                .trim()
            if (clean.isBlank()) continue

            if (clean == "nao" || clean == "ainda nao") {
                previousLineWasNegation = true
                continue
            }
            if (previousLineWasNegation) {
                previousLineWasNegation = false
                continue
            }

            if (clean.contains("?") || completionNegationsOrFuture.any { clean.contains(it) }) {
                continue
            }

            val tokens = completionTokenRegex.findAll(clean).map { it.value }.toList()
            if (tokens.isEmpty() || isActionInfinitiveVerb(tokens[0])) {
                continue
            }

            for (idx in tokens.indices) {
                val tok = tokens[idx]
                if (tok == "ja") {
                    val next1 = tokens.getOrNull(idx + 1)
                    val next2 = tokens.getOrNull(idx + 2)
                    val isJaTarget = { t: String? ->
                        t != null && (t in completedStateWords || t in copulaWords || t in jaFollowerWords)
                    }
                    if (isJaTarget(next1) || isJaTarget(next2)) return true
                }

                if (tok in copulaWords) {
                    val next1 = tokens.getOrNull(idx + 1)
                    val next2 = tokens.getOrNull(idx + 2)
                    if (next1 != null) {
                        if (next1 in completionAdverbWords) {
                            if (next2 != null && (next2 in completedStateWords || next2 == "aqui")) return true
                        } else {
                            if (next1 in completedStateWords || next1 == "aqui") return true
                            if (next1 == "em" && next2 == "casa") return true
                        }
                    }
                    if (next2 != null && (next2 in completedStateWords || next2 == "aqui")) {
                        return true
                    }
                }

                if (idx >= 2 && tok in completedStateWords) {
                    val nextTok = tokens.getOrNull(idx + 1)
                    if (nextTok == null || nextTok !in determinerWords) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun hasShoppingSignal(lower: String): Boolean {
        if (shoppingKeywords.any { lower.contains(it) }) return true
        return lower.contains("ir no mercado") ||
            lower.contains("passar no mercado") ||
            lower.contains("pegar ") && (lower.contains("kg") || lower.contains("litro") || lower.contains("caixa"))
    }

    internal fun detectMissingReimbursementFields(text: String): List<String> {
        val lower = text.lowercase()
        val missing = mutableListOf<String>()
        val hasAmount = Regex("""(r\$|€|\$|eur|brl)\s*\d|\d+[.,]\d{2}""").containsMatchIn(lower)
        val hasDate = Regex("""\d{1,2}/\d{1,2}(/\d{2,4})?|hoje|ontem|amanh[ãa]""").containsMatchIn(lower)
        if (!hasAmount) missing.add("valor")
        if (!hasDate) missing.add("data")
        missing.add("comprovante")
        return missing
    }

    internal fun isNonActionableNoise(text: String): Boolean {
        var clean = stripDiacritics(text)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) return true

        val knownPhrases = listOf(
            "voice message", "mensagem de voz", "audio message",
            "gravando audio", "mensagem encaminhada", "forwarded",
            "encaminhada", "no text"
        )
        for (phrase in knownPhrases) {
            clean = clean.replace(phrase, " ")
        }

        val timeRegex = Regex("""^\d{1,2}[:h]\d{2}$""")
        val noiseWords = setOf(
            "voice", "message", "mensagem", "voz", "audio", "play", "pause",
            "reproduzir", "pausar", "foto", "photo", "imagem", "image",
            "video", "sticker", "figurinha", "gif", "documento", "document",
            "arquivo", "file", "encaminhada", "forwarded", "online",
            "digitando", "typing", "lida", "entregue", "visto", "hoje",
            "ontem", "ok", "kkk", "kkkk", "kkkkk", "rs", "sim", "nao",
            "oi", "ola", "bom", "dia", "boa", "tarde", "noite", "tudo",
            "bem", "por", "ai"
        )

        val remainingChars = clean
            .split(Regex("[^a-z0-9:%]+"))
            .map { it.trim { c -> !c.isLetterOrDigit() && c != ':' && c != '%' } }
            .filter { tok ->
                tok.isNotEmpty() &&
                    !timeRegex.matches(tok) &&
                    !(tok.endsWith("%") && tok.dropLast(1).all { it.isDigit() }) &&
                    !(tok.endsWith("x") && tok.dropLast(1).all { it.isDigit() || it == '.' }) &&
                    !tok.all { it.isDigit() } &&
                    tok !in noiseWords
            }
            .sumOf { it.length }

        return remainingChars < 3
    }

    internal fun extractCleanEvidence(rawText: String, isReceipt: Boolean = false): String {
        val receiptMode = isReceipt || looksLikeReceipt(rawText)
        val maxLines = if (receiptMode) 45 else 24
        val maxChars = if (receiptMode) 3000 else 1800
        val timeOnlyRegex = Regex("""^\d{1,2}:\d{2}$""")
        val batteryOrPercentRegex = Regex("""^\d{1,3}%$""")
        val speedRegex = Regex("""^\d+(\.\d+)?x$""", RegexOption.IGNORE_CASE)
        val digitsOnlyRegex = Regex("""^\d+$""")
        val meaningfulLines = rawText
            .lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { line ->
                val lower = line.lowercase()
                line.length >= 3 &&
                    !timeOnlyRegex.matches(line) &&
                    !batteryOrPercentRegex.matches(line) &&
                    !speedRegex.matches(line) &&
                    !digitsOnlyRegex.matches(line) &&
                    lower !in uiNoiseExactLines
            }
            .distinct()

        return meaningfulLines.take(maxLines).joinToString("\n").take(maxChars)
    }
}
