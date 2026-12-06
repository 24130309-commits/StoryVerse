"use strict";

function isEligibleStory(data) {
  return Boolean(data)
    && data.status === "published"
    && typeof data.title === "string"
    && data.title.trim().length > 0;
}

function normalize(value) {
  return String(value || "")
    .toLowerCase()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/đ/g, "d")
    .replace(/[^a-z0-9\s]/g, " ")
    .trim();
}

function rankStories(stories, question) {
  const terms = normalize(question).split(/\s+/).filter((term) => term.length >= 3);
  return stories.map((story) => {
    const data = story.data || {};
    const searchable = normalize([
      data.title,
      data.description,
      data.authorName,
      ...(Array.isArray(data.categories) ? data.categories : []),
    ].join(" "));
    const score = terms.reduce((total, term) => total + (searchable.includes(term) ? 1 : 0), 0);
    return { ...story, score };
  }).filter((story) => story.score > 0)
    .sort((left, right) => right.score - left.score);
}

function selectRelevantStories(stories, question, requestedStoryId, maxSources) {
  const eligible = stories.filter((story) => isEligibleStory(story.data));
  const focused = eligible.find((story) => story.id === requestedStoryId);
  const ranked = rankStories(eligible, question)
    .filter((story) => !focused || story.id !== focused.id);
  return focused
    ? [focused, ...ranked].slice(0, maxSources)
    : ranked.slice(0, maxSources);
}

module.exports = { isEligibleStory, normalize, rankStories, selectRelevantStories };
