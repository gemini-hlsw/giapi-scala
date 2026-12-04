// Copyright (c) 2016-2026 Association of Universities for Research in Astronomy, Inc. (AURA)
// For license information see LICENSE or https://opensource.org/licenses/BSD-3-Clause

package giapi.client.scorpio

import cats.effect.*
import cats.effect.std.UUIDGen
import giapi.client.Giapi
import giapi.client.GiapiClient

/** Client for Scorpio */
sealed trait ScorpioClient[F[_]] extends GiapiClient[F]

object ScorpioClient {
  private final class ScorpioClientImpl[F[_]](override val giapi: Giapi[F])
      extends ScorpioClient[F]

  def simulatedScorpioClient[F[_]: Temporal]: Resource[F, ScorpioClient[F]] =
    Giapi.simulatedGiapiConnection[F].newGiapiConnection.map(new ScorpioClientImpl(_))

  def scorpioClient[F[_]: Async: UUIDGen](
    name: String,
    url:  String
  ): Resource[F, ScorpioClient[F]] =
    Giapi
      .giapiConnection[F](s"$name-commands", url, Nil)
      .newGiapiConnection
      .map(new ScorpioClientImpl(_))
}
