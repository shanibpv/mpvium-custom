## Added
- Fetch IMDb ratings, movie details, extended cast with actor portraits, and IMDb reviews (when directly accessible), while keeping poster and backdrop artwork from TMDb/Metahub.
- Publish rolling preview APKs to the GitHub Releases tab (`preview` pre-release) on pushes to `main`.

## Changed
- Center-align the Cast section, portraits, actor names, and character roles on the movie details screen.
- Keep Home and grid refreshes incremental so already-cached posters and metadata are preserved and only unfetched or missing items are fetched.
