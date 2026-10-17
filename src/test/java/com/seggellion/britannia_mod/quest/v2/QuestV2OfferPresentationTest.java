package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.client.gui.QuestV2OfferPresentation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2OfferPresentationTest {
    @Test
    void everyAdvertisedOfferIsReachableAcrossPagesLargerThanOneScreen() {
        int count = 25, screenCapacity = 7;
        boolean[] reachable = new boolean[count];
        QuestV2OfferPresentation.Page page = QuestV2OfferPresentation.page(count, 0, screenCapacity);
        while (true) {
            page.offerIndices().forEach(index -> reachable[index] = true);
            if (!page.hasNext()) break;
            page = QuestV2OfferPresentation.page(count, page.nextFirst(), screenCapacity);
        }
        for (int index = 0; index < count; index++) assertTrue(reachable[index], "unreachable offer " + index);
        assertEquals(List.of(21, 22, 23, 24), page.offerIndices());
        assertEquals(14, QuestV2OfferPresentation.page(count, page.previousFirst(), screenCapacity).firstOffer());
    }
}
