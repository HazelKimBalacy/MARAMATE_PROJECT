const MOVIES = [
  { id: 'avengers-doomsday', title: 'Avengers: Doomsday', runtime: '2h 45m', rating: 'PG-13', poster: '/posters/avengers-doomsday.avif' },
  { id: 'moana', title: 'Moana', runtime: '1h 55m', rating: 'PG', poster: '/posters/moana.jpg' },
  { id: 'street-fighter', title: 'Street Fighter', runtime: '2h', rating: 'PG-13', poster: '/posters/street-fighter.webp' },
  { id: 'michael', title: 'Michael', runtime: '2h 7m', rating: 'PG', poster: '/posters/michael.png' },
  { id: 'scary-movie', title: 'Scary Movie', runtime: '1h 15m', rating: 'R', poster: '/posters/scary-movie.jpg' },
  { id: 'mortal-kombat-ii', title: 'Mortal Kombat II', runtime: null, rating: null, poster: '/posters/mortal-kombat-ii.jpg' },
]

export default function MovieCards() {
  return (
    <ul className="movie-grid" aria-label="Movie catalog">
      {MOVIES.map((movie) => (
        <li key={movie.id}>
          <article className="movie-card movie-poster-card">
            <img className="movie-poster" src={movie.poster} alt="" loading="lazy" />
            <span className="movie-card-info">
              <span className="movie-card-title">{movie.title}</span>
              <span className="movie-card-meta">
                {movie.runtime && movie.rating
                  ? `${movie.runtime} · Rated ${movie.rating}`
                  : 'Runtime and rating to be announced'}
              </span>
            </span>
          </article>
        </li>
      ))}
    </ul>
  )
}
