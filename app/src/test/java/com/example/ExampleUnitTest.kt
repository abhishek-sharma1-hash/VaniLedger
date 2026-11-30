package com.example

import com.example.data.InventoryItem
import com.example.data.InventoryMatcher
import com.example.data.TransactionType
import com.example.data.UserProfile
import com.example.data.VoiceLanguage
import com.example.voice.ReminderIntentHelper
import com.example.voice.VoiceLedgerParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun parsesHinglishCreditSentenceCorrectly() {
        val parsed = VoiceLedgerParser.parse(
            "Ramesh ko do packet doodh aur cheeni ka 180 rupaye udhaar likho"
        )
        assertEquals("Ramesh", parsed.customerName)
        assertEquals("180", parsed.amountText)
        assertEquals(TransactionType.CREDIT, parsed.type)
        assertTrue(parsed.itemsNote.contains("doodh", ignoreCase = true))
        assertTrue(parsed.itemsNote.contains("cheeni", ignoreCase = true))
    }

    @Test
    fun keywordOnlyParserStripsConversationalNoise() {
        val inventory = listOf(
            InventoryItem(id = "1", name = "Aashirvaad Atta", aliases = "atta, flour", quantity = 25.0, unit = "kg"),
            InventoryItem(id = "2", name = "Amul Milk", aliases = "doodh, milk", quantity = 10.0, unit = "packet")
        )
        val parsed = VoiceLedgerParser.parse(
            transcript = "Hello bhaiya aaj Ramesh ko 2 kg atta le gaya 120 rupaye udhaar likh do please",
            inventory = inventory
        )
        assertEquals("Ramesh", parsed.customerName)
        assertEquals("120", parsed.amountText)
        assertEquals(TransactionType.CREDIT, parsed.type)
        assertTrue(parsed.itemsNote.contains("Atta", ignoreCase = true))
        assertFalse(parsed.itemsNote.contains("hello", ignoreCase = true))
        assertFalse(parsed.itemsNote.contains("bhaiya", ignoreCase = true))
        assertFalse(parsed.itemsNote.contains("please", ignoreCase = true))
    }

    @Test
    fun parsesHinglishPaidSentenceCorrectly() {
        val parsed = VoiceLedgerParser.parse("Suresh ne 500 rupaye jama kiye")
        assertEquals("Suresh", parsed.customerName)
        assertEquals("500", parsed.amountText)
        assertEquals(TransactionType.PAID, parsed.type)
    }

    @Test
    fun parsesDevanagariHindiCreditCorrectly() {
        val parsed = VoiceLedgerParser.parse("रमेश को 2 पैकेट दूध और चीनी का 180 रुपये उधार लिखो")
        assertEquals("रमेश", parsed.customerName)
        assertEquals("180", parsed.amountText)
        assertEquals(TransactionType.CREDIT, parsed.type)
    }

    @Test
    fun formatsHindiEnglishConfirmationSpeech() {
        val speech = VoiceLedgerParser.buildConfirmationSpeech(
            customerName = "Ramesh",
            amount = 180.0,
            type = TransactionType.CREDIT,
            language = VoiceLanguage.HINGLISH
        )
        assertEquals("Ramesh ke khate mein 180 rupaye jod diye gaye hain.", speech)
    }

    @Test
    fun autoDeductsInventoryFromHinglishAndQuantityAfterNameEntries() {
        val inventory = listOf(
            InventoryItem(id = "1", name = "Atta", quantity = 25.0, unit = "kg"),
            InventoryItem(id = "2", name = "Milk", aliases = "doodh", quantity = 10.0, unit = "packet"),
            InventoryItem(id = "3", name = "Sugar", quantity = 12.0, unit = "kg")
        )

        val deductions = InventoryMatcher.computeDeductions(
            itemsNote = "do kilo atta aur 500 gram cheeni",
            inventory = inventory
        )
        assertEquals(2, deductions.size)

        val updated = InventoryMatcher.applyDeductions(inventory, deductions)
        assertEquals(23.0, updated.first { it.id == "1" }.quantity, 0.01)
        assertEquals(11.5, updated.first { it.id == "3" }.quantity, 0.01)

        // Multi-item without comma/aur and quantity after item name
        val deductionsNoComma = InventoryMatcher.computeDeductions(
            itemsNote = "atta 3 kg doodh 2 packet",
            inventory = inventory
        )
        assertEquals(2, deductionsNoComma.size)
        assertEquals(3.0, deductionsNoComma.first { it.itemId == "1" }.deductAmount, 0.01)
        assertEquals(2.0, deductionsNoComma.first { it.itemId == "2" }.deductAmount, 0.01)
    }

    @Test
    fun upiPaymentLinkOnlyIncludedWhenValidUpiIdConfigured() {
        val profileNoUpi = UserProfile(storeName = "Ganesh Kirana", upiId = "")
        val msgNoUpi = ReminderIntentHelper.buildReminderMessage(
            customerName = "Ramesh",
            amount = 180.0,
            itemsNote = "2 kg Atta",
            profile = profileNoUpi,
            includePaymentLink = true
        )
        assertFalse(msgNoUpi.contains("upi://pay", ignoreCase = true))

        val profileWithUpi = UserProfile(storeName = "Ganesh Kirana", upiId = "ganesh@okaxis")
        val msgWithUpi = ReminderIntentHelper.buildReminderMessage(
            customerName = "Ramesh",
            amount = 180.0,
            itemsNote = "2 kg Atta",
            profile = profileWithUpi,
            includePaymentLink = true
        )
        assertTrue(msgWithUpi.contains("upi://pay", ignoreCase = true))
        assertTrue(msgWithUpi.contains("ganesh@okaxis", ignoreCase = true))
    }

    @Test
    fun parsesHandsFreeVoiceConfirmCommands() {
        assertEquals(
            VoiceLedgerParser.VoiceConfirmCommand.CONFIRM_SAVE,
            VoiceLedgerParser.parseConfirmationCommand("Haan save kar do")
        )
        assertEquals(
            VoiceLedgerParser.VoiceConfirmCommand.CONFIRM_SAVE,
            VoiceLedgerParser.parseConfirmationCommand("Theek hai")
        )
        assertEquals(
            VoiceLedgerParser.VoiceConfirmCommand.RETRY,
            VoiceLedgerParser.parseConfirmationCommand("Dobara bolo")
        )
        assertEquals(
            VoiceLedgerParser.VoiceConfirmCommand.CANCEL,
            VoiceLedgerParser.parseConfirmationCommand("Cancel")
        )
    }

    @Test
    fun triggersAutoHandsFreeOnlyWhenAllFourRequiredDetailsArePresent() {
        val inventory = listOf(
            InventoryItem(id = "1", name = "Aashirvaad Atta", aliases = "atta, flour", quantity = 25.0, unit = "kg"),
            InventoryItem(id = "2", name = "Amul Milk", aliases = "doodh, milk", quantity = 10.0, unit = "packet")
        )

        // All 4 details present (Name + Item + Quantity + Amount) -> true
        val completeWithInventory = VoiceLedgerParser.parse(
            transcript = "Ramesh ko 2 kg atta 120 rupaye udhaar",
            inventory = inventory
        )
        assertTrue(completeWithInventory.hasValidName)
        assertTrue(completeWithInventory.hasValidItem)
        assertTrue(completeWithInventory.hasExplicitQuantity)
        assertTrue(completeWithInventory.hasValidAmount)
        assertTrue(completeWithInventory.isCompleteForAutoHandsFree)

        val completeWithoutInventory = VoiceLedgerParser.parse(
            transcript = "Ramesh ko 2 packet doodh 120 udhaar"
        )
        assertTrue(completeWithoutInventory.hasExplicitQuantity)
        assertTrue(completeWithoutInventory.isCompleteForAutoHandsFree)

        // Missing quantity -> must NOT auto-stop
        val missingQuantity = VoiceLedgerParser.parse(
            transcript = "Ramesh ko atta 120 udhaar",
            inventory = inventory
        )
        assertTrue(missingQuantity.hasValidName)
        assertTrue(missingQuantity.hasValidItem)
        assertTrue(missingQuantity.hasValidAmount)
        assertFalse(missingQuantity.hasExplicitQuantity)
        assertFalse(missingQuantity.isCompleteForAutoHandsFree)

        // Missing item and quantity -> must NOT auto-stop
        val paidOnly = VoiceLedgerParser.parse("Suresh ne 500 rupaye jama kiye")
        assertFalse(paidOnly.isCompleteForAutoHandsFree)

        // Missing amount -> must NOT auto-stop
        val missingAmount = VoiceLedgerParser.parse(
            transcript = "Ramesh ko 2 kg atta udhaar",
            inventory = inventory
        )
        assertFalse(missingAmount.hasValidAmount)
        assertFalse(missingAmount.isCompleteForAutoHandsFree)
    }
}

