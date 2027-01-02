# Changelog

## [Unreleased]

### Added
- A notice at the top of every page that says this is a demo shop with test payments.
- A Returns & Refunds page, and a Contact Support form that emails the shop. Both are linked in the footer.

### Fixed
- Links near the bottom of a page opened the next page scrolled down. Pages now open at the top.
- Sending email gives up after 10 seconds instead of waiting forever when the mail server doesn't answer.

## [1.0.0] - 2026-12-29

The first release, live at [getshopkart.com](https://getshopkart.com) with Razorpay in test mode.

### Highlights
- **Orders need a verified payment.** The server prices the cart, checks Razorpay's signature and places each order once.
- **Orders survive a closed browser.** A Razorpay webhook places the order if the customer never returns to the page.
- **Unreported payments are found.** Every five minutes the shop asks Razorpay about unfinished payments from the last day.
- **Refunds are automatic.** Cancelled, returned, sold-out and changed-cart payments are refunded, with retries if Razorpay is down.
- **Sizes and colours count.** The chosen option is saved on the order and uses its own stock.

### Added
- Scripts in `deploy/` that set up, update, back up and restore the shop on one small AWS Lightsail server, with automatic HTTPS.
- The server installs new versions by itself, and returns to the old one if a version does not start.
- Visitors can browse, search and fill a cart before signing in. The cart then moves into their account.
- A log message when a webhook call is rejected, so a wrong secret is easy to spot.
- People stay signed in for up to 30 days without a visit, using a refresh token that changes on every use.
- "Log out of all devices" on the profile page.
- The home page has a section for each category. Its banners show real categories and prices instead of made-up sales.
- The live shop has its own address, [getshopkart.com](https://getshopkart.com). `www` and the old address forward to it.
- Real photos for all 48 demo products, with their sources in `docs/demo-images/CREDITS.md`.
- Links to the author's website, Instagram, YouTube and LinkedIn in the footer.

### Changed
- Logging out now ends the session on the server too. Everyone has to sign in once after this update.
- Order tracking moved to the account menu and to each order. "Forgot password?" is under the password box.
- The shop opens first instead of the login page, including after an old session has run out.
- New sign-in and sign-up pages, which show the visitor's cart. New customers are signed in straight away.
- After signing in, people return to the page they came from.
- Reviews show "Asha R." instead of the full name, because product pages are now public.
- Product photos fill their tiles. "You May Also Like" lines up with the rest of the page.
- Browsers keep the app's versioned files for a year, so repeat visits load faster.
- Memory use is capped, so the shop fits a small, cheap server.
- The unfinished microservices version moved to the `archive/microservices` branch.

### Fixed
- Notifications and order emails name the products instead of saying "order #2".
- Pop-up messages covered the Cart and Sign in buttons.
- Clicking a related product changed the address but not the product.
- On phones: the cart, payment form, orders and admin pages were cut off, Add to Cart needed a mouse, and iPhones zoomed in on every text box.
- The cart count in the header was missing after a reload and didn't change on product pages.
- Unpaid orders, other customers' orders and negative cart totals were possible.
- Customers could read each other's notifications, wishlists and order items.
- Order tracking called an endpoint that did not exist.
- The Order Items page was always empty, so nobody could write a review.
- Notifications only worked on `localhost`.
- Cancelling an order did not return stock or money.
- Coupons stayed applied after the cart fell below their minimum.
- Deleting a product also removed it from past orders. This is now refused.
- The default address was never filled in at checkout.
- A product deleted during payment could leave the customer charged for it. They are now refunded.
- Failed admin actions showed nothing, and other messages appeared twice.
- Mistyped page addresses showed raw data instead of the "not found" page.
- The health check failed when email was not configured.
- A cart could stay stuck loading after a refused change, and stayed visible after logout.

### Security
- Login tokens belong to a user id, not an email address, and end when the password is reset.
- Repeated wrong passwords and reset requests are limited.
- There is no default admin password.
- SVG uploads are refused, because they can carry scripts.
- Public tracking no longer shows a name, address or amount.
- Reviews need a delivered order, and there is one per customer and product.

### Upgrading an existing database
- Back it up first. Flyway updates the schema on the first start.
- Everyone has to log in again.
- If two accounts share an email, the upgrade stops. `V3__unique_customer_email.sql` explains how to fix that.
- Orders placed before this version have no payment record, so refund those in the Razorpay dashboard.
