import { useState } from 'react'
import { geocodeAddress, getCurrentPosition, reverseGeocode } from '../geocode.js'

export default function PublicHomePage({ onSearch, onSellerSignIn }) {
  const [locationText, setLocationText] = useState('')
  const [productQuery, setProductQuery] = useState('')
  const [error, setError] = useState('')
  const [locating, setLocating] = useState(false)

  async function handleUseGps() {
    setLocating(true)
    setError('')
    try {
      const { lat, lng } = await getCurrentPosition()
      const address = await reverseGeocode(lat, lng)
      setLocationText(address || `${lat.toFixed(4)}, ${lng.toFixed(4)}`)
    } catch (err) {
      setError(err.message)
    } finally {
      setLocating(false)
    }
  }

  async function handleSearch(e) {
    e.preventDefault()
    if (!productQuery.trim()) {
      setError('Enter something you\'re looking for.')
      return
    }
    setError('')

    let location = null
    if (locationText.trim()) {
      const result = await geocodeAddress(locationText.trim())
      if (!result) {
        setError('Could not find that location. Try a more specific address, or use GPS.')
        return
      }
      location = { lat: result.lat, lng: result.lng }
    } else {
      try {
        location = await getCurrentPosition()
      } catch (err) {
        setError('Enter a location above, or allow GPS access, to search nearby shops.')
        return
      }
    }

    onSearch({ query: productQuery.trim(), location })
  }

  return (
    <div className="landing-page">
      <header className="landing-topbar">
        <div className="brand"><img src="/images/shop-icon.png" alt="" className="brand-icon-img" /> Shop Spot</div>
        <div className="landing-topbar-actions">
          <button className="ghost" type="button">About us</button>
          <button onClick={onSellerSignIn} type="button">Seller sign in</button>
        </div>
      </header>

      <div className="landing-hero">
        <img src="/images/grocery-bag-illustration.png" alt="" className="hero-illustration hero-illustration-left" />
        <img src="/images/cart-illustration.png" alt="" className="hero-illustration hero-illustration-right" />

        <h1>FIND THE NEAREST SHOPS.<br />SAVE TIME, <span className="accent">SHOP SMART.</span></h1>

        {error && <div className="auth-error" style={{ maxWidth: 600, marginBottom: 12 }}>{error}</div>}

        <form className="landing-search" onSubmit={handleSearch}>
          <div className="landing-search-field">
            <span className="icon">📍</span>
            <input
              placeholder="Enter your location"
              value={locationText}
              onChange={(e) => setLocationText(e.target.value)}
            />
            <button type="button" className="link-btn" onClick={handleUseGps} disabled={locating}>
              {locating ? '…' : '⌖'}
            </button>
          </div>
          <div className="landing-search-field">
            <span className="icon">🔍</span>
            <input
              placeholder="Search for grocery, item or more"
              value={productQuery}
              onChange={(e) => setProductQuery(e.target.value)}
            />
          </div>
          <button type="submit" className="landing-search-submit">Search</button>
        </form>

        <div className="landing-about">
          <h3>about us:</h3>
          <p>
            <span className="accent">ShopSpot</span> is a smart product discovery platform that connects customers
            with nearby local shops. Our goal is to make finding everyday products faster, easier, and more convenient.
          </p>
        </div>
      </div>
    </div>
  )
}
