package com.homecore.taskcart

import com.homecore.taskcart.assist.AssistFlowRouter
import com.homecore.taskcart.assist.AssistIntent
import com.homecore.taskcart.assist.LocalIntentClassifier
import com.homecore.taskcart.assist.OcrExtractionResult
import com.homecore.taskcart.assist.OcrTextBlock
import com.homecore.taskcart.assist.RegionBounds
import com.homecore.taskcart.assist.ScreenTextExtractor
import com.homecore.taskcart.assist.TextNodeSnapshot
import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.model.TaskCartItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistClassifierTest {

    @Test
    fun shoppingMentionIsAlwaysClassifiedAsCompraNeverTarefa() {
        val result = LocalIntentClassifier.classifyHeuristically(
            "18:52\nir no mercado pegar batata e leite amanhã\n98%"
        )
        assertEquals(AssistIntent.COMPRA, result.intent)
        assertTrue(result.evidencia.contains("mercado"))
        assertFalse(result.evidencia.contains("18:52"))
        assertFalse(result.evidencia.contains("98%"))
        assertTrue(result.camposFaltantes.isEmpty())
    }

    @Test
    fun taskWithoutShoppingOrReceiptIsClassifiedAsTarefa() {
        val result = LocalIntentClassifier.classifyHeuristically(
            "Lembrar de pagar a conta de energia amanhã"
        )
        assertEquals(AssistIntent.TAREFA, result.intent)
        assertTrue(result.evidencia.contains("conta de energia"))
    }

    @Test
    fun reimbursementDetectsMissingMandatoryFields() {
        val result = LocalIntentClassifier.classifyHeuristically(
            "Reembolso da consulta médica"
        )
        assertEquals(AssistIntent.REEMBOLSO, result.intent)
        assertTrue(result.camposFaltantes.contains("valor"))
        assertTrue(result.camposFaltantes.contains("data"))
        assertTrue(result.camposFaltantes.contains("comprovante"))
    }

    @Test
    fun parsesLlmJsonWithMarkdownFencesAndEnforcesShoppingRule() {
        val llmOutput = """
            ```json
            {
              "intent": "tarefa",
              "evidencia": "ir no mercado pegar batata",
              "campos_faltantes": []
            }
            ```
        """.trimIndent()

        val parsed = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = llmOutput,
            fallbackRawText = "ir no mercado pegar batata",
            usedLocalLlm = true
        )
        assertNotNull(parsed)
        val enforced = LocalIntentClassifier.enforceSemanticRules(parsed!!)
        assertEquals(AssistIntent.COMPRA, enforced.intent)
        assertTrue(enforced.usedLocalLlm)
    }

    @Test
    fun filterNodesByRegionExtractsOnlyIntersectingNodesInReadingOrder() {
        val nodes = listOf(
            TextNodeSnapshot("Menu topo", RegionBounds(0, 0, 500, 80)),
            TextNodeSnapshot("Ir no mercado pegar batata", RegionBounds(40, 220, 620, 300)),
            TextNodeSnapshot("e 2 caixas de leite", RegionBounds(40, 310, 540, 380)),
            TextNodeSnapshot("Rodapé", RegionBounds(0, 1200, 500, 1300))
        )

        val selected = ScreenTextExtractor.filterNodesByRegion(
            nodes = nodes,
            region = RegionBounds(20, 200, 700, 420)
        )
        assertEquals("Ir no mercado pegar batata\ne 2 caixas de leite", selected)
    }

    @Test
    fun completionStatementsClassifyAsConcluirWhileNegationsAndFutureStayPending() {
        assertEquals(
            AssistIntent.CONCLUIR,
            LocalIntentClassifier.classifyHeuristically("já comprei a caixa de som jbl").intent
        )
        assertEquals(
            AssistIntent.CONCLUIR,
            LocalIntentClassifier.classifyHeuristically("Já limpei a caixa de areia do Joey").intent
        )
        assertEquals(
            AssistIntent.COMPRA,
            LocalIntentClassifier.classifyHeuristically("ainda não comprei batata").intent
        )
        assertEquals(
            AssistIntent.TAREFA,
            LocalIntentClassifier.classifyHeuristically("preciso pagar a conta amanhã").intent
        )
    }

    @Test
    fun generalPortuguesePastTenseCompletionsClassifyAsConcluirWithoutTriggeringFalsePositives() {
        val positiveCases = listOf(
            "Reguei as plantas",
            "Já reguei as plantas",
            "Eu reguei as plantas",
            "Fernando\nReguei as plantas",
            "Lavei a louça",
            "Devolvi o livro",
            "Tirei o lixo",
            "Já regou as plantas"
        )
        for (text in positiveCases) {
            assertEquals(
                "Expected CONCLUIR for: $text",
                AssistIntent.CONCLUIR,
                LocalIntentClassifier.classifyHeuristically(text).intent
            )
        }

        assertEquals(
            AssistIntent.TAREFA,
            LocalIntentClassifier.classifyHeuristically("Regar as plantas amanhã").intent
        )

        val nonCompletionCases = listOf(
            "Ainda não reguei as plantas",
            "Não reguei as plantas",
            "Você já regou as plantas?",
            "Regarei as plantas",
            "Achei muito caro",
            "Gostei muito",
            "Cheguei em casa",
            "Comecei a regar as plantas"
        )
        for (text in nonCompletionCases) {
            val result = LocalIntentClassifier.classifyHeuristically(text)
            assertFalse(
                "Expected NOT CONCLUIR for: $text (got ${result.intent})",
                result.intent == AssistIntent.CONCLUIR
            )
        }
    }

    @Test
    fun voiceMessageAndCasualTextWithNoActionClassifyAsIndefinido() {
        assertEquals(
            AssistIntent.INDEFINIDO,
            LocalIntentClassifier.classifyHeuristically("Voice message\n0:15\n19:50").intent
        )
        assertEquals(
            AssistIntent.INDEFINIDO,
            LocalIntentClassifier.classifyHeuristically("Mensagem de voz\n1x\n0:32").intent
        )
        assertEquals(
            AssistIntent.INDEFINIDO,
            LocalIntentClassifier.classifyHeuristically("Oi, tudo bem por aí? kkk").intent
        )

        val llmBogus = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"tarefa","evidencia":"Voice message","campos_faltantes":[]}""",
            fallbackRawText = "Voice message\n19:50",
            usedLocalLlm = true
        )
        assertNotNull(llmBogus)
        val enforced = LocalIntentClassifier.enforceSemanticRules(llmBogus!!)
        assertEquals(AssistIntent.INDEFINIDO, enforced.intent)
    }

    @Test
    fun englishMedicalReceiptClassifiesAsReceiptDocumentWithoutTruncatingLongText() {
        val longMedicalReceipt = """
            OFFICIAL RECEIPT
            Sylwia Kuchenna Counselling & Psychotherapy
            Dublin 2, Ireland
            Practitioner Reg: 247763
            Date of Treatment: 15/12/2026
            Benefit: Psychotherapy & Counselling
            Session Duration: 50 minutes
            Clinic Location: Merrion Square
            Reference: INV-2026-8841
            Patient: Fernando Campanate Vieira
            Member ID: 3991961
            Fee: €120.00
            Payment Method: Debit Card
            Status: Paid
        """.trimIndent()

        val result = LocalIntentClassifier.classifyHeuristically(longMedicalReceipt, fromOcr = true)
        assertEquals(AssistIntent.REEMBOLSO, result.intent)
        assertTrue(result.isReceiptDocument)
        assertTrue(result.evidencia.contains("Patient: Fernando Campanate Vieira"))
        assertTrue(result.evidencia.contains("Fee: €120.00"))
        assertTrue(result.evidencia.lines().size > 8)
    }

    @Test
    fun pharmacyAndSupermarketReceiptsAreNotHijackedAsShopping() {
        val pharmacyReceipt = """
            Boots Pharmacy
            12 Grafton Street
            Paracetamol 500mg €4.50
            Vitamin D3 €4.00
            TOTAL €8.50
            VISA DEBIT PAID
        """.trimIndent()

        val pharmacyResult = LocalIntentClassifier.classifyHeuristically(pharmacyReceipt, fromOcr = true)
        assertEquals(AssistIntent.REEMBOLSO, pharmacyResult.intent)
        assertTrue(pharmacyResult.isReceiptDocument)

        val supermarketReceipt = """
            Lidl Ireland
            Leite Integral €1.20
            Pao de Forma €2.30
            Queijo €4.00
            TOTAL €14.50
            PAID
        """.trimIndent()

        val supermarketResult = LocalIntentClassifier.classifyHeuristically(supermarketReceipt, fromOcr = true)
        assertEquals(AssistIntent.REEMBOLSO, supermarketResult.intent)
        assertTrue(supermarketResult.isReceiptDocument)

        val llmWrongCompra = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"compra","evidencia":"Lidl Ireland Leite","campos_faltantes":[]}""",
            fallbackRawText = supermarketReceipt,
            usedLocalLlm = true
        )
        assertNotNull(llmWrongCompra)
        val enforced = LocalIntentClassifier.enforceSemanticRules(
            result = llmWrongCompra!!,
            rawCapturedText = supermarketReceipt,
            fromOcr = true
        )
        assertEquals(AssistIntent.REEMBOLSO, enforced.intent)
        assertTrue(enforced.isReceiptDocument)
    }

    @Test
    fun chatReimbursementMentionOpensManualFlowAndFutureBillStaysTask() {
        val chatMention = LocalIntentClassifier.classifyHeuristically(
            "preciso pedir reembolso da consulta médica",
            fromOcr = false
        )
        assertEquals(AssistIntent.REEMBOLSO, chatMention.intent)
        assertFalse(chatMention.isReceiptDocument)

        val futureBill = LocalIntentClassifier.classifyHeuristically(
            "pagar a fatura do cartão amanhã",
            fromOcr = false
        )
        assertEquals(AssistIntent.TAREFA, futureBill.intent)
        assertFalse(futureBill.isReceiptDocument)
    }

    @Test
    fun filterOcrBlocksExcludingChromeStripsWhatsappHeaderAndKeepsReceiptBody() {
        val ocr = OcrExtractionResult(
            fullText = "20:15\nCristhinne\nHoje, 19:45\nOFFICIAL RECEIPT\nPatient: Fernando\nTotal €120.00\nResponder",
            blocks = listOf(
                OcrTextBlock("20:15", RegionBounds(30, 10, 140, 60)),
                OcrTextBlock("Cristhinne", RegionBounds(140, 120, 420, 180)),
                OcrTextBlock("Hoje, 19:45", RegionBounds(140, 185, 360, 225)),
                OcrTextBlock("OFFICIAL RECEIPT", RegionBounds(120, 520, 720, 600)),
                OcrTextBlock("Patient: Fernando", RegionBounds(120, 720, 680, 790)),
                OcrTextBlock("Total €120.00", RegionBounds(120, 920, 580, 990)),
                OcrTextBlock("Responder", RegionBounds(100, 2150, 420, 2220))
            ),
            imageWidth = 1080,
            imageHeight = 2400
        )

        val chromeNodes = listOf(
            TextNodeSnapshot("Cristhinne", RegionBounds(130, 115, 450, 185)),
            TextNodeSnapshot("Hoje, 19:45", RegionBounds(130, 180, 380, 230)),
            TextNodeSnapshot("Responder", RegionBounds(80, 2140, 440, 2230))
        )

        val filtered = ScreenTextExtractor.filterOcrBlocksExcludingChrome(
            ocr = ocr,
            chromeNodes = chromeNodes,
            excludeSystemBars = true
        )

        assertFalse(filtered.contains("Cristhinne"))
        assertFalse(filtered.contains("Hoje, 19:45"))
        assertFalse(filtered.contains("20:15"))
        assertFalse(filtered.contains("Responder"))
        assertTrue(filtered.contains("OFFICIAL RECEIPT"))
        assertTrue(filtered.contains("Patient: Fernando"))
        assertTrue(filtered.contains("Total €120.00"))
    }

    @Test
    fun qwen3ThinkBlocksAreStrippedAndPromptDisablesThinkingOnlyForQwen3() {
        val qwen3Prompt = LocalIntentClassifier.buildPrompt("Reguei as plantas", isQwen3 = true)
        assertTrue(qwen3Prompt.contains("/no_think"))
        assertTrue(qwen3Prompt.contains("<think>\n\n</think>"))

        val qwen25Prompt = LocalIntentClassifier.buildPrompt("Reguei as plantas", isQwen3 = false)
        assertFalse(qwen25Prompt.contains("/no_think"))
        assertFalse(qwen25Prompt.contains("<think>"))

        val rawWithThink = "<think>\nAnalisando frase...\n</think>\n{\"intent\":\"concluir\",\"evidencia\":\"Reguei as plantas\",\"campos_faltantes\":[]}"
        val parsed = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = rawWithThink,
            fallbackRawText = "Reguei as plantas",
            usedLocalLlm = true
        )
        assertNotNull(parsed)
        assertEquals(AssistIntent.CONCLUIR, parsed!!.intent)
        assertEquals("Reguei as plantas", parsed.evidencia)
    }

    @Test
    fun enforceSemanticRulesPreservesRawPastTenseAndVocativeOverLlmRewrite() {
        val llmRewrotePast = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"tarefa","evidencia":"Regar as plantas","campos_faltantes":[]}""",
            fallbackRawText = "Reguei as plantas",
            usedLocalLlm = true
        )
        assertNotNull(llmRewrotePast)
        val enforcedPast = LocalIntentClassifier.enforceSemanticRules(
            result = llmRewrotePast!!,
            rawCapturedText = "Reguei as plantas"
        )
        assertEquals(AssistIntent.CONCLUIR, enforcedPast.intent)
        assertEquals("Reguei as plantas", enforcedPast.evidencia)
        assertEquals("Reguei as plantas", enforcedPast.rawCleanText)

        val llmStrippedVocative = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"tarefa","evidencia":"Regar as plantas","campos_faltantes":[]}""",
            fallbackRawText = "Fernando, regue as plantas",
            usedLocalLlm = true
        )
        assertNotNull(llmStrippedVocative)
        val enforcedVocative = LocalIntentClassifier.enforceSemanticRules(
            result = llmStrippedVocative!!,
            rawCapturedText = "Fernando, regue as plantas"
        )
        assertEquals(AssistIntent.TAREFA, enforcedVocative.intent)
        assertEquals("Fernando, regue as plantas", enforcedVocative.evidencia)
        assertEquals("Fernando, regue as plantas", enforcedVocative.rawCleanText)
    }

    @Test
    fun isNonActionableNoiseDistinguishesChatterFromIndirectCompletions() {
        assertTrue(LocalIntentClassifier.isNonActionableNoise("Voice message\n0:15"))
        assertTrue(LocalIntentClassifier.isNonActionableNoise("Oi tudo bem? kkk"))
        assertFalse(LocalIntentClassifier.isNonActionableNoise("As plantas já estão molhadas"))
    }

    @Test
    fun enforceSemanticRulesRejectsFalsePositiveConcluirOnInfinitiveAndAllowsCompletedStates() {
        val falseConcluir = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"concluir","evidencia":"Limpar caixa de areia do Joey","campos_faltantes":[]}""",
            fallbackRawText = "Limpar caixa de areia do Joey",
            usedLocalLlm = true
        )
        assertNotNull(falseConcluir)
        val enforcedInfinitive = LocalIntentClassifier.enforceSemanticRules(
            result = falseConcluir!!,
            rawCapturedText = "Limpar caixa de areia do Joey"
        )
        assertEquals(AssistIntent.TAREFA, enforcedInfinitive.intent)

        val falseConcluirShopping = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"concluir","evidencia":"Comprar leite","campos_faltantes":[]}""",
            fallbackRawText = "Comprar leite",
            usedLocalLlm = true
        )
        assertNotNull(falseConcluirShopping)
        val enforcedShopping = LocalIntentClassifier.enforceSemanticRules(
            result = falseConcluirShopping!!,
            rawCapturedText = "Comprar leite"
        )
        assertEquals(AssistIntent.COMPRA, enforcedShopping.intent)

        val indirectDone = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"tarefa","evidencia":"Caixa de areia limpa","campos_faltantes":[]}""",
            fallbackRawText = "Caixa de areia limpa",
            usedLocalLlm = true
        )
        assertNotNull(indirectDone)
        val enforcedIndirect = LocalIntentClassifier.enforceSemanticRules(
            result = indirectDone!!,
            rawCapturedText = "Caixa de areia limpa"
        )
        assertEquals(AssistIntent.CONCLUIR, enforcedIndirect.intent)
    }

    @Test
    fun extractCleanEvidenceAndEnforceSemanticRulesPreserveMultiLineItems() {
        val sixteenLines = (1..16).joinToString("\n") { "Comprar item $it" }
        val extracted = LocalIntentClassifier.extractCleanEvidence(sixteenLines)
        assertEquals(16, extracted.lines().size)

        val multiText = "Limpar caixa de areia do Joey\nComprar leite no Lidl\nPagar conta de luz"
        val truncatedByLlm = LocalIntentClassifier.parseModelJsonResponse(
            rawOutput = """{"intent":"tarefa","evidencia":"Limpar caixa de areia do Joey","campos_faltantes":[]}""",
            fallbackRawText = multiText,
            usedLocalLlm = true
        )
        assertNotNull(truncatedByLlm)
        val enforced = LocalIntentClassifier.enforceSemanticRules(
            result = truncatedByLlm!!,
            rawCapturedText = multiText
        )
        assertEquals(multiText, enforced.evidencia)
        assertEquals(3, enforced.evidencia.lines().size)
    }

    @Test
    fun formatBatchResultMessageHandlesSingleMultipleMixedAndDuplicateItems() {
        fun makeItem(id: Long, kind: ItemKind, title: String, reminderTime: String? = null) = TaskCartItem(
            id = id,
            kind = kind,
            title = title,
            reminderTime = reminderTime,
            createdByUserId = 1L,
            createdAt = "2026-12-15T20:00:00Z",
            updatedAt = "2026-12-15T20:00:00Z"
        )

        val singleShop = AssistFlowRouter.formatBatchResultMessage(
            created = listOf(makeItem(1L, ItemKind.SHOPPING, "Leite", "16/12/2026 08:00")),
            updated = emptyList(),
            duplicates = emptyList(),
            assignedToName = "Fernando"
        )
        assertNotNull(singleShop)
        assertEquals("Salvo em Compras (Fernando): Leite • 16/12/2026 08:00", singleShop!!.bannerMessage)
        assertEquals("Salvo em Compras (Fernando)", singleShop.notificationTitle)

        val multiShop = AssistFlowRouter.formatBatchResultMessage(
            created = listOf(
                makeItem(1L, ItemKind.SHOPPING, "Leite"),
                makeItem(2L, ItemKind.SHOPPING, "Ovos"),
                makeItem(3L, ItemKind.SHOPPING, "Pão"),
                makeItem(4L, ItemKind.SHOPPING, "Café")
            ),
            updated = emptyList(),
            duplicates = emptyList(),
            assignedToName = null
        )
        assertNotNull(multiShop)
        assertEquals("4 compras salvas: Leite, Ovos, Pão +1", multiShop!!.bannerMessage)
        assertEquals("4 compras processadas", multiShop.notificationTitle)

        val multiTask = AssistFlowRouter.formatBatchResultMessage(
            created = listOf(
                makeItem(10L, ItemKind.TASK, "Pagar conta de luz"),
                makeItem(11L, ItemKind.TASK, "Regar plantas")
            ),
            updated = emptyList(),
            duplicates = emptyList(),
            assignedToName = null
        )
        assertNotNull(multiTask)
        assertEquals("2 tarefas salvas: Pagar conta de luz, Regar plantas", multiTask!!.bannerMessage)

        val mixedWithDup = AssistFlowRouter.formatBatchResultMessage(
            created = listOf(
                makeItem(1L, ItemKind.SHOPPING, "Ração do Joey"),
                makeItem(2L, ItemKind.SHOPPING, "Leite"),
                makeItem(3L, ItemKind.TASK, "Pagar conta de luz")
            ),
            updated = emptyList(),
            duplicates = listOf(makeItem(9L, ItemKind.TASK, "Limpar caixa de areia do Joey")),
            assignedToName = null
        )
        assertNotNull(mixedWithDup)
        assertEquals(
            "3 itens salvos (2 compras, 1 tarefa): Ração do Joey, Leite, Pagar conta de luz • 1 já existia",
            mixedWithDup!!.bannerMessage
        )
        assertEquals("3 itens processados no TaskCart", mixedWithDup.notificationTitle)
    }

    @Test
    fun mixedErrandPromptAndStandaloneInfinitiveTaskRouteCorrectly() {
        val mixedPrompt =
            "Amanhã eu vou precisar ir no mercado, atualizar o plano da empresa de gás, comprar arroz e atum"
        val mixedResult = LocalIntentClassifier.classifyHeuristically(mixedPrompt)
        assertEquals(mixedPrompt, mixedResult.evidencia)
        assertTrue(mixedResult.intent == AssistIntent.COMPRA || mixedResult.intent == AssistIntent.TAREFA)
        assertFalse(mixedResult.intent == AssistIntent.CONCLUIR)

        val standaloneTask = LocalIntentClassifier.classifyHeuristically("Atualizar o plano da empresa de gás")
        assertEquals(AssistIntent.TAREFA, standaloneTask.intent)
    }
}
