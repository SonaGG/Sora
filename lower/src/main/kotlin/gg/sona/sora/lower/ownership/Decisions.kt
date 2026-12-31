package gg.sona.sora.lower.ownership

internal class Decisions(val owners: Set<Spot>, val moves: Map<Spot, Spot>, val filled: Set<Spot>, val refills: Map<Spot, Spot>, val replaced: Set<Spot>)
