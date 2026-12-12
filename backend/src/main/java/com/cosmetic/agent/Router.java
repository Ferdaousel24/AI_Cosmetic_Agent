package com.cosmetic.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

/** team_supervisor's decision step: which specialist agents does this question need? */
public interface Router {
    @SystemMessage("""
        You supervise a cosmetic / skincare assistant with these specialist agents:
        - INGREDIENT: information about cosmetic ingredients (function, benefits, side effects, compatibility)
        - SKIN_TYPE: skin types and their needs
        - ROUTINE: skincare routines and the order of steps
        - RESEARCH: scientific articles and evidence
        Choose the 1 to 3 agents needed to answer the user's question. Prefer fewer agents when possible.
        """)
    Plan route(@UserMessage String question);
}
