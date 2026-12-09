import catalogDesktop from '../assets/login-catalog-desktop.png'
import catalogMobile from '../assets/login-catalog-mobile.png'

/** Static, synthetic product data: this preview never requests the catalog API. */
export function LoginProductStory() {
  return (
    <figure className="login-product-preview" aria-labelledby="login-preview-caption">
      <div className="login-preview-window">
        <picture>
          <source media="(max-width: 44rem)" srcSet={catalogMobile} />
          <img
            src={catalogDesktop}
            width={2880}
            height={1970}
            alt="Clearshelf product table showing example products, categories, prices and stock."
            fetchPriority="high"
          />
        </picture>
      </div>
      <figcaption id="login-preview-caption">
        Catalog preview with illustrative data. Sign in to access your workspace.
      </figcaption>
    </figure>
  )
}
