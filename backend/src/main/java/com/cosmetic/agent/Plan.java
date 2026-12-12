package com.cosmetic.agent;

import java.util.List;

/** Routing decision made by the supervisor. */
public record Plan(List<AgentName> agents) {}
