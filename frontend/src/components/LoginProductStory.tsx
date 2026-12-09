import { formatCurrency } from '../format/currency'

const sampleProducts = [
  { name: 'Example Trail Backpack', category: 'Outdoor', price: 49, stock: 25 },
  { name: 'Example Desk Lamp', category: 'Office', price: 39, stock: 12 },
  { name: 'Example Travel Mug', category: 'Kitchen', price: 19, stock: 0 },
  { name: 'Example Notebook', category: 'Office', price: 12, stock: 60 },
  { name: 'Example Keyboard', category: 'Office', price: 89, stock: 14 },
]

/** Static, synthetic product data: this preview never requests the catalog API. */
export function LoginProductStory() {
  return (
    <figure className="login-product-preview" aria-labelledby="login-preview-caption">
      <div className="login-preview-window">
        <table aria-label="Example products">
          <thead>
            <tr>
              <th scope="col">Product</th>
              <th scope="col">Category</th>
              <th scope="col">Price</th>
              <th scope="col" className="login-preview-stock">Stock</th>
            </tr>
          </thead>
          <tbody>
            {sampleProducts.map(({ name, category, price, stock }) => (
              <tr key={name}>
                <th scope="row">{name}</th>
                <td><span className="login-preview-category">{category}</span></td>
                <td>{formatCurrency(price)}</td>
                <td className="login-preview-stock">{stock}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <figcaption id="login-preview-caption">
        Catalog preview with illustrative data. Sign in to access your workspace.
      </figcaption>
    </figure>
  )
}
