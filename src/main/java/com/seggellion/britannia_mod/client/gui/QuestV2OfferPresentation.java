package com.seggellion.britannia_mod.client.gui;

import java.util.List;
import java.util.stream.IntStream;

/** Pure pagination model for the interface-only v2 offer picker. */
public final class QuestV2OfferPresentation {
    private QuestV2OfferPresentation() {}

    public record Page(List<Integer> offerIndices, int firstOffer, int lastOfferExclusive,
                       int totalOffers, int capacity) {
        public boolean hasPrevious() { return firstOffer > 0; }
        public boolean hasNext() { return lastOfferExclusive < totalOffers; }
        public int previousFirst() { return Math.max(0, firstOffer - capacity); }
        public int nextFirst() { return Math.min(Math.max(0, totalOffers - 1), lastOfferExclusive); }
    }

    public static Page page(int offerCount, int requestedFirst, int requestedCapacity) {
        int total = Math.max(0, offerCount);
        int capacity = Math.max(1, requestedCapacity);
        int maximumFirst = total == 0 ? 0 : ((total - 1) / capacity) * capacity;
        int first = Math.max(0, Math.min(requestedFirst, maximumFirst));
        int last = Math.min(total, first + capacity);
        return new Page(IntStream.range(first, last).boxed().toList(), first, last, total, capacity);
    }
}
